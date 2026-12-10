package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.DashboardInfo;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleInfo;
import com.smartstock.desktop.api.SalesPage;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillingRecoveryViewTest {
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
        assertTrue(startup.await(5, TimeUnit.SECONDS));
    }

    @Test
    void invoicePreviewUsesResizableDecoratedWindowAndPrintsLongInvoicesAsPages() throws Exception {
        BillingView[] viewRef = new BillingView[1];
        Stage[] previewRef = new Stage[1];
        List<InvoiceItem> invoiceItems = new ArrayList<>();
        for (int i = 1; i <= 20; i++) {
            Product product = new Product(i, "Product " + i, "General", "SKU-" + i, "each",
                    new BigDecimal("2.00"), new BigDecimal("100"), BigDecimal.ZERO, BigDecimal.ZERO);
            invoiceItems.add(new InvoiceItem(product, BigDecimal.ONE, new BigDecimal("2.00"),
                    new BigDecimal("2.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                    new BigDecimal("2.00"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("2.00")));
        }
        Invoice invoice = new Invoice("INV-TEST", LocalDateTime.of(2026, 12, 5, 12, 0), invoiceItems,
                new BigDecimal("40.00"), BigDecimal.ZERO, new BigDecimal("40.00"), BigDecimal.ZERO,
                new BigDecimal("40.00"), PaymentMethod.CASH, new BigDecimal("50.00"), new BigDecimal("10.00"));
        runOnFxThread(() -> {
            viewRef[0] = new BillingView(testApi(new AtomicInteger(), new AtomicInteger()));
            previewRef[0] = viewRef[0].createInvoicePreviewStage(invoice);
            Stage preview = previewRef[0];
            assertEquals(StageStyle.DECORATED, preview.getStyle());
            assertEquals(BillingView.INVOICE_PREVIEW_WIDTH, preview.getWidth(), 0.1);
            assertEquals(BillingView.INVOICE_PREVIEW_HEIGHT, preview.getHeight(), 0.1);
            assertTrue(preview.isResizable());
            assertTrue(preview.getScene().getRoot().lookupAll(".billing-preview-scroll").stream()
                    .anyMatch(ScrollPane.class::isInstance));
            assertTrue(preview.getScene().getRoot().lookupAll(".button").stream()
                    .filter(Button.class::isInstance).map(Button.class::cast)
                    .anyMatch(button -> button.getText().equals("Print Invoice")));
            assertEquals(3, viewRef[0].createInvoicePrintPages(invoice).size());
        });
        runOnFxThread(() -> previewRef[0].close());
    }

    @Test
    void uncertainSaleLocksBillingControlsAndPreventsAutomaticRetry() throws Exception {
        AtomicInteger postCalls = new AtomicInteger();
        AtomicInteger historyCalls = new AtomicInteger();
        BackendApi api = testApi(postCalls, historyCalls);
        AtomicReference<DashboardView> dashboardRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();

        runOnFxThread(() -> {
            DashboardView dashboard = new DashboardView(api,
                    new ShopProfile(1L, "Owner", "owner@example.com", 2L, "Shop", "Town"), () -> { });
            dashboardRef.set(dashboard);
            Stage stage = new Stage();
            stageRef.set(stage);
            stage.setScene(new Scene(dashboard, 1400, 950));
            stage.show();
            ((Button) findNode(dashboard, "workspace-nav-sales")).fire();
        });
        awaitFxQueue();

        DashboardView dashboard = dashboardRef.get();
        runOnFxThread(() -> {
            Button addProduct = (Button) findNode(dashboard, "billing-add-product-5");
            assertNotNull(addProduct);
            findFieldByPrompt(dashboard, "Required").setText("0");
            addProduct.fire();
            findFieldByText(dashboard, "0.00").setText("10");
            findButtonByText(dashboard, "Complete sale").fire();
        });
        awaitFxQueue();

        runOnFxThread(() -> {
            assertEquals(1, postCalls.get());
            assertTrue(findButtonByText(dashboard, "Complete sale").isDisabled());
            assertTrue(findButtonByText(dashboard, "Clear cart").isDisabled());
            assertTrue(dashboard.lookup(".billing-cart-table").isDisabled());
            assertTrue(findFieldByText(dashboard, "0").isDisabled());
            assertTrue(findFieldByPrompt(dashboard, "Required").isDisabled());
            ((Button) findNode(dashboard, "billing-add-product-5")).fire();
            assertTrue(findButtonByText(dashboard, "Complete sale").isDisabled());
            findButtonByText(dashboard, "New bill").fire();
            assertEquals(1, postCalls.get(), "Uncertain sale must never retry the original sale POST.");
        });

        runOnFxThread(() -> {
            dashboard.close();
            stageRef.get().close();
        });
    }

    private static BackendApi testApi(AtomicInteger postCalls, AtomicInteger historyCalls) {
        ShopProfile profile = new ShopProfile(1L, "Owner", "owner@example.com", 2L, "Shop", "Town");
        ProductInfo product = new ProductInfo(5L, "Tea", "TEA-5", "Drinks", "box",
                BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ONE, true, new BigDecimal("10"), false);
        SaleInfo uncertainSuccess = new SaleInfo(77L, null, new BigDecimal("10.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.0000"), "CASH",
                List.of(new SaleInfo.Item(5L, "Tea", 1, BigDecimal.ONE, "box",
                        new BigDecimal("10.00"), new BigDecimal("10.0000"))));
        SaleInfo historySale = new SaleInfo(77L, Instant.now(), new BigDecimal("10.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("10.0000"), "CASH", List.of(new SaleInfo.Item(5L, "Tea", 1,
                        BigDecimal.ONE, "box", new BigDecimal("10.00"), new BigDecimal("10.0000"))));
        DashboardInfo dashboard = new DashboardInfo(
                new DashboardInfo.Inventory(1, BigDecimal.TEN, BigDecimal.TEN, BigDecimal.TEN, 0, 0, 0, List.of()),
                new DashboardInfo.Sales(BigDecimal.ZERO, 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO),
                new DashboardInfo.Purchases(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, List.of()),
                List.of(), List.of(), List.of(),
                new DashboardInfo.BusinessSummary("", "", "", ""),
                List.of(), List.of(), List.of(), List.of());
        return (BackendApi) Proxy.newProxyInstance(BackendApi.class.getClassLoader(),
                new Class<?>[]{BackendApi.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "currentProfile" -> Optional.of(profile);
                    case "dashboard" -> CompletableFuture.completedFuture(dashboard);
                    case "listProducts" -> CompletableFuture.completedFuture(List.of(product));
                    case "createSale" -> {
                        postCalls.incrementAndGet();
                        yield CompletableFuture.completedFuture(uncertainSuccess);
                    }
                    case "listSales" -> {
                        historyCalls.incrementAndGet();
                        yield CompletableFuture.completedFuture(new SalesPage(List.of(historySale), 0, 50, 1L, 1, null));
                    }
                    default -> throw new UnsupportedOperationException(method.getName());
                });
    }

    private static Node findNode(Parent parent, String id) {
        if (id.equals(parent.getId())) return parent;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) return child;
            if (child instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Button findButtonByText(Parent root, String text) {
        return root.lookupAll(".button").stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .filter(button -> text.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing button: " + text));
    }

    private static TextField findFieldByPrompt(Parent root, String prompt) {
        return root.lookupAll(".text-field").stream()
                .filter(TextField.class::isInstance)
                .map(TextField.class::cast)
                .filter(field -> prompt.equals(field.getPromptText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing text field with prompt: " + prompt));
    }

    private static TextField findFieldByText(Parent root, String text) {
        return root.lookupAll(".text-field").stream()
                .filter(TextField.class::isInstance)
                .map(TextField.class::cast)
                .filter(field -> text.equals(field.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing text field with text: " + text));
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable exception) {
                failure.set(exception);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(15, TimeUnit.SECONDS));
        if (failure.get() != null) throw new AssertionError(failure.get());
    }

    private static void awaitFxQueue() throws Exception {
        runOnFxThread(() -> { });
    }
}
