package com.smartstock.desktop.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleInfo;
import com.smartstock.desktop.api.SaleRequest;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.ui.BillingView;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class BillingLiveE2ETest {
    private static final String PASSWORD = "TestPass123!";
    private static final ApplicationConfig CONFIG =
            new ApplicationConfig(URI.create("http://127.0.0.1:8080"));

    @BeforeAll
    static void initializeJavaFx() throws Exception {
        CountDownLatch startup = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                startup.countDown();
            });
        } catch (IllegalStateException alreadyStarted) {
            Platform.setImplicitExit(false);
            startup.countDown();
        }
        assertTrue(startup.await(10, TimeUnit.SECONDS));
    }

    @Test
    void completesAndRecoversPersistedSaleWithoutDuplicateOrStockDrift() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String identity = UUID.randomUUID().toString();
        BackendApiClient api = new BackendApiClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
        api.register(new OwnerRegistrationRequest("Billing UI Test " + identity, "1 Billing Test Road",
                "Billing Test Owner", "desktop-billing-" + identity + "@example.test",
                PASSWORD, PASSWORD)).get(15, TimeUnit.SECONDS);
        ProductInfo product = api.createProduct(new CreateProductRequest(
                "Billing Recovery Item " + identity, "BR-" + identity.substring(0, 8),
                "Verification", "pcs", new BigDecimal("40.00"), new BigDecimal("110.00"),
                new BigDecimal("1.0000"), new BigDecimal("5.0000"))).get(15, TimeUnit.SECONDS);

        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<BillingView> viewRef = new AtomicReference<>();
        AtomicReference<SaleInfo> committedSale = new AtomicReference<>();
        BackendApi uncertainNetwork = uncertainResponseAfterCommit(api, committedSale);
        runOnFxThread(() -> {
            Stage stage = new Stage();
            BillingView view = new BillingView(uncertainNetwork);
            stage.setScene(new Scene(view, 1600, 1000));
            stage.show();
            stageRef.set(stage);
            viewRef.set(view);
        });
        BillingView view = viewRef.get();
        Stage stage = stageRef.get();
        awaitFx(() -> nodeText(view, "billing-status").contains("products loaded"));
        runOnFxThread(() -> {
            ((TextField) requireNode(view, "billing-tax-rate")).setText("0");
            Button add = (Button) requireNode(view, "billing-add-product-" + product.id());
            add.fire();
            add.fire();
            ((TextField) requireNode(view, "billing-amount-received")).setText("220");
        });
        awaitFx(() -> ((TableView<?>) requireNode(view, "billing-cart-table")).getItems().size() == 1
                && ((Button) requireNode(view, "billing-complete-sale")).isDisable() == false);
        runOnFxThread(() -> ((Button) requireNode(view, "billing-complete-sale")).fire());
        awaitFx(() -> committedSale.get() != null);
        awaitFx(() -> nodeText(view, "billing-status").contains("outcome is uncertain"));
        assertEquals(1, tableSize(view, "billing-cart-table"),
                "The pending cart must stay available until the uncertain sale is reconciled.");

        scheduleDialogButton("Confirm selected sale");
        runOnFxThread(() -> ((Button) requireNode(view, "billing-sales-history")).fire());
        awaitFx(() -> nodeText(view, "billing-invoice-number").startsWith("SS-SALE-")
                && !((Button) requireNode(view, "billing-preview-invoice")).isDisable());
        scheduleDialogButton("Close");
        awaitFx(() -> javafx.stage.Window.getWindows().stream().filter(window -> window.isShowing()).count() == 1);

        assertEquals(0, tableSize(view, "billing-cart-table"));
        assertTrue(buttonDisabled(view, "billing-complete-sale"));
        assertFalse(buttonDisabled(view, "billing-preview-invoice"));
        assertFalse(buttonDisabled(view, "billing-print-invoice"));

        var savedSales = api.listSales(0, 20).get(15, TimeUnit.SECONDS);
        SaleInfo persisted = savedSales.content().stream()
                .filter(sale -> sale.items().stream().anyMatch(item -> product.id().equals(item.productId())))
                .findFirst().orElseThrow();
        assertEquals(new BigDecimal("2.0000"), persisted.items().getFirst().quantity());
        assertEquals(new BigDecimal("220.0000"), persisted.totalAmount());
        assertEquals("SS-SALE-" + persisted.id(), nodeText(view, "billing-invoice-number"));
        assertEquals(new BigDecimal("3.0000"),
                api.getProduct(product.id()).get(15, TimeUnit.SECONDS).currentStock());

        runOnFxThread(() -> {
            stage.close();
            api.logout();
        });
    }

    private static BackendApi uncertainResponseAfterCommit(BackendApiClient delegate,
            AtomicReference<SaleInfo> committedSale) {
        return (BackendApi) Proxy.newProxyInstance(BackendApi.class.getClassLoader(),
                new Class<?>[] { BackendApi.class }, (proxy, method, args) -> {
                    if ("createSale".equals(method.getName())) {
                        return delegate.createSale((SaleRequest) args[0]).thenCompose(sale -> {
                            committedSale.set(sale);
                            return CompletableFuture.failedFuture(new IOException(
                                    "Synthetic connection loss after server commit."));
                        });
                    }
                    try {
                        return method.invoke(delegate, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
    }

    private static void scheduleDialogButton(String text) {
        Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            if (clickDialogButton(text)) return;
            javafx.animation.PauseTransition pause =
                    new javafx.animation.PauseTransition(javafx.util.Duration.millis(50));
            pause.setOnFinished(event -> Platform.runLater(poll[0]));
            pause.play();
        };
        Platform.runLater(poll[0]);
    }

    private static boolean clickDialogButton(String text) {
        for (var window : javafx.stage.Window.getWindows()) {
            if (!window.isShowing() || window.getScene() == null) continue;
            Node button = window.getScene().getRoot().lookupAll(".button").stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .filter(candidate -> text.equals(candidate.getText()))
                    .findFirst().orElse(null);
            if (button instanceof Button found) {
                found.fire();
                return true;
            }
        }
        return false;
    }

    private static int tableSize(Parent root, String id) {
        return ((TableView<?>) requireNode(root, id)).getItems().size();
    }

    private static boolean buttonDisabled(Parent root, String id) {
        return ((Button) requireNode(root, id)).isDisable();
    }

    private static String nodeText(Parent root, String id) {
        Node node = root.lookup("#" + id);
        return node instanceof javafx.scene.control.Label label ? label.getText() : "";
    }

    private static Node requireNode(Parent root, String id) {
        Node node = root.lookup("#" + id);
        if (node == null) throw new IllegalStateException("Could not find JavaFX node " + id);
        return node;
    }

    private static void awaitFx(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            AtomicReference<Boolean> result = new AtomicReference<>(false);
            runOnFxThread(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(50);
        }
        assertTrue(false, "Timed out waiting for JavaFX state.");
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                complete.countDown();
            }
        });
        assertTrue(complete.await(10, TimeUnit.SECONDS), "JavaFX thread did not respond.");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
