package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.SupplierRequest;
import com.smartstock.desktop.config.ApplicationConfig;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class PurchasesLiveE2ETest {
    private static final ObjectMapper JSON = new ObjectMapper();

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
    @EnabledIfEnvironmentVariable(named = "SMARTSTOCK_LIVE_E2E", matches = "true")
    void createsOrdersPartiallyReceivesAndCompletesPurchaseThroughLiveDesktopView() throws Exception {
        BackendApiClient api = new BackendApiClient(HttpClient.newHttpClient(),
                new ApplicationConfig(URI.create("http://127.0.0.1:8080")));
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        api.register(new OwnerRegistrationRequest("Desktop purchase test " + suffix, "Isolated test address",
                "Synthetic Desktop Owner", "desktop-purchase-" + suffix + "@example.test",
                "TestOnly!Pass1234", "TestOnly!Pass1234")).join();
        var supplier = api.createSupplier(new SupplierRequest("Desktop supplier " + suffix,
                "Test Contact", "9876543210", "desktop-supplier-" + suffix + "@example.test",
                "Test Road", "Pune", "Maharashtra", "411001", "Rice", "NET_30", "Synthetic test")).join();
        var product = api.createProduct(new CreateProductRequest("Desktop rice " + suffix, "DESK-" + suffix,
                "Test", "kg", new BigDecimal("2.0000"), new BigDecimal("4.0000"),
                new BigDecimal("2.0000"), new BigDecimal("5.0000"))).join();
        JsonNode draft = api.purchases("POST", "", Map.of(
                "supplierId", supplier.id(),
                "purchasedAt", Instant.now().toString(),
                "invoiceNumber", "DESKTOP-" + suffix,
                "invoiceDate", LocalDate.now().toString(),
                "paymentStatus", "UNPAID",
                "paymentMethod", "BANK",
                "notes", "Live JavaFX purchase receipt workflow",
                "additionalCharges", "0.0000",
                "items", List.of(Map.of(
                        "productId", product.id(),
                        "quantity", "4.0000",
                        "unitCost", "2.0000",
                        "discountAmount", "0.0000",
                        "taxRate", "0.0000")))).join();
        long purchaseId = draft.path("id").asLong();
        long purchaseItemId = draft.path("items").get(0).path("id").asLong();
        assertEquals("DRAFT", draft.path("status").asText());
        api.purchases("POST", "/" + purchaseId + "/order", null).join();
        assertEquals(0, new BigDecimal("5.0000").compareTo(api.getProduct(product.id()).join().currentStock()));

        AtomicReference<PurchasesView> viewRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        runOnFxThread(() -> {
            PurchasesView view = new PurchasesView(api);
            viewRef.set(view);
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 1450, 950));
            stage.show();
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            stageRef.set(stage);
        });

        try {
            await(() -> onFxValue(() -> findList(viewRef.get()) != null));
            selectPurchase(viewRef.get(), purchaseId);
            assertEquals("ORDERED", api.purchases("GET", "/" + purchaseId, null).join().path("status").asText());
            assertEquals(0, new BigDecimal("5.0000").compareTo(api.getProduct(product.id()).join().currentStock()));

            receiveThroughUi(viewRef.get(), purchaseId, purchaseItemId, "2.0000", "UI-BATCH-" + suffix);
            assertEquals(0, new BigDecimal("7.0000").compareTo(api.getProduct(product.id()).join().currentStock()));
            assertEquals("PARTIALLY_RECEIVED",
                    api.purchases("GET", "/" + purchaseId, null).join().path("status").asText());

            receiveThroughUi(viewRef.get(), purchaseId, purchaseItemId, "2.0000", "UI-BATCH-" + suffix);
            assertEquals(0, new BigDecimal("7.0000").compareTo(api.getProduct(product.id()).join().currentStock()),
                    "Repeating the cumulative receipt must not increase stock twice");

            receiveThroughUi(viewRef.get(), purchaseId, purchaseItemId, "4.0000", "UI-BATCH-" + suffix);
            JsonNode finalPurchase = api.purchases("GET", "/" + purchaseId, null).join();
            assertEquals("RECEIVED", finalPurchase.path("status").asText());
            assertEquals(0, new BigDecimal("4.0000").compareTo(
                    new BigDecimal(finalPurchase.path("items").get(0).path("receivedQuantity").asText())));
            assertEquals(0, new BigDecimal("9.0000").compareTo(api.getProduct(product.id()).join().currentStock()));
            assertEquals(1, api.supplierPurchaseHistory(supplier.id(), 0, 20).join().totalElements());
        } finally {
            runOnFxThread(stageRef.get()::close);
        }
    }

    private static void receiveThroughUi(PurchasesView view, long purchaseId, long itemId,
            String cumulativeQuantity, String batchNumber) throws Exception {
        selectPurchase(view, purchaseId);
        await(() -> onFxValue(() -> findButton(view, "Receive stock") != null));
        runOnFxThread(() -> {
            setField(view, "purchase-receive-quantity-" + itemId, cumulativeQuantity);
            setField(view, "purchase-receive-batch-" + itemId, batchNumber);
            DatePicker expiry = (DatePicker) findNode(view, "purchase-receive-expiry-" + itemId);
            expiry.setValue(LocalDate.of(2027, 12, 31));
            confirmNextAlert();
            findButton(view, "Receive stock").fire();
        });
        await(() -> onFxValue(() -> !view.isDisabled()
                && findButton(view, "Receive stock") == null));
    }

    private static void selectPurchase(PurchasesView view, long purchaseId) throws Exception {
        await(() -> onFxValue(() -> findList(view) != null && !findList(view).getItems().isEmpty()));
        runOnFxThread(() -> {
            ListView<JsonNode> list = findList(view);
            int index = -1;
            for (int i = 0; i < list.getItems().size(); i++) {
                if (list.getItems().get(i).path("id").asLong() == purchaseId) {
                    index = i;
                    break;
                }
            }
            assertTrue(index >= 0, "Purchase list should contain #" + purchaseId);
            list.getSelectionModel().clearSelection();
            list.getSelectionModel().select(index);
        });
        await(() -> onFxValue(() -> findButton(view, "Receive stock") != null
                || findButton(view, "Mark as ordered") != null));
    }

    private static void confirmNextAlert() {
        PauseTransition confirm = new PauseTransition(Duration.millis(120));
        confirm.setOnFinished(event -> Window.getWindows().stream()
                .filter(Window::isShowing)
                .filter(Stage.class::isInstance)
                .map(Stage.class::cast)
                .map(Stage::getScene)
                .filter(scene -> scene != null && scene.getRoot() instanceof DialogPane)
                .map(scene -> (DialogPane) scene.getRoot())
                .map(pane -> pane.lookupButton(javafx.scene.control.ButtonType.OK))
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .findFirst()
                .ifPresent(Button::fire));
        confirm.play();
    }

    private static ListView<JsonNode> findList(Parent root) {
        if (root instanceof ListView<?> list && !list.getItems().isEmpty()
                && list.getItems().get(0) instanceof JsonNode) {
            @SuppressWarnings("unchecked")
            ListView<JsonNode> result = (ListView<JsonNode>) list;
            return result;
        }
        for (Node node : root.getChildrenUnmodifiable()) {
            if (node instanceof Parent nested) {
                ListView<JsonNode> found = findList(nested);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Button findButton(Parent root, String text) {
        if (root instanceof Button button && text.equals(button.getText())) return button;
        for (Node node : root.getChildrenUnmodifiable()) {
            if (node instanceof Parent nested) {
                Button found = findButton(nested, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void setField(Parent root, String id, String value) {
        Node found = findNode(root, id);
        assertTrue(found instanceof TextField, "Missing text field " + id);
        ((TextField) found).setText(value);
    }

    private static Node findNode(Parent root, String id) {
        if (id.equals(root.getId())) return root;
        for (Node node : root.getChildrenUnmodifiable()) {
            if (id.equals(node.getId())) return node;
            if (node instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean onFxValue(BooleanSupplier condition) {
        AtomicReference<Boolean> result = new AtomicReference<>(false);
        try {
            runOnFxThread(() -> result.set(condition.getAsBoolean()));
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
        return result.get();
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(80);
        }
        assertTrue(condition.getAsBoolean(), "Timed out waiting for live JavaFX purchase workflow.");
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
        if (failure.get() != null) {
            if (failure.get() instanceof Exception exception) throw exception;
            if (failure.get() instanceof Error error) throw error;
            throw new RuntimeException(failure.get());
        }
    }
}
