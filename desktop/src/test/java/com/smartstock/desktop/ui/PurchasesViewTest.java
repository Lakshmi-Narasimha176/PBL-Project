package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartstock.desktop.api.BackendApi;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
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

class PurchasesViewTest {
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
    void receivingPurchaseSubmitsCumulativeQuantityBatchAndExpiry() throws Exception {
        AtomicReference<Map<?, ?>> submittedReceipt = new AtomicReference<>();
        BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) -> {
                    if (!method.getName().equals("purchases")) return null;
                    String httpMethod = (String) args[0];
                    String suffix = (String) args[1];
                    if (httpMethod.equals("GET") && suffix.startsWith("?")) {
                        return java.util.concurrent.CompletableFuture.completedFuture(
                                JSON.readTree("""
                                        {"content":[{"id":47,"supplierName":"Vendor","invoiceNumber":"INV-47",
                                          "totalAmount":"8.0000","status":"ORDERED","paymentStatus":"UNPAID"}]}
                                        """));
                    }
                    if (httpMethod.equals("GET") && suffix.equals("/47")) {
                        return java.util.concurrent.CompletableFuture.completedFuture(
                                JSON.readTree("""
                                        {"id":47,"supplierName":"Vendor","status":"ORDERED",
                                         "subtotal":"8.0000","discountAmount":"0.0000","taxAmount":"0.0000",
                                         "additionalCharges":"0.0000","totalAmount":"8.0000",
                                         "paymentStatus":"UNPAID","paymentMethod":"",
                                         "items":[{"id":305,"productName":"Rice","quantity":"4.0000",
                                           "receivedQuantity":"0.0000","unit":"kg"}]}
                                        """));
                    }
                    if (httpMethod.equals("POST") && suffix.equals("/47/receive")) {
                        submittedReceipt.set((Map<?, ?>) args[2]);
                        return java.util.concurrent.CompletableFuture.completedFuture(
                                JSON.readTree("{\"id\":47,\"status\":\"PARTIALLY_RECEIVED\"}"));
                    }
                    return java.util.concurrent.CompletableFuture.failedFuture(
                            new AssertionError("Unexpected purchase API call: " + httpMethod + " " + suffix));
                });

        AtomicReference<PurchasesView> view = new AtomicReference<>();
        AtomicReference<Stage> mainStage = new AtomicReference<>();
        runOnFxThread(() -> {
            PurchasesView purchases = new PurchasesView(api);
            view.set(purchases);
            Stage stage = new Stage();
            stage.setScene(new Scene(purchases, 1300, 900));
            stage.show();
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();
            mainStage.set(stage);
        });
        try {
            runOnFxThread(() -> {
                @SuppressWarnings("unchecked")
                ListView<JsonNode> purchaseList = (ListView<JsonNode>) findNode(view.get(), "ListView");
                assertEquals(1, purchaseList.getItems().size());
                purchaseList.getSelectionModel().selectFirst();
            });
            runOnFxThread(() -> {
                assertEquals("0.0000",
                        ((TextField) findNode(view.get(), "purchase-receive-quantity-305")).getText());
                ((TextField) findNode(view.get(), "purchase-receive-quantity-305")).setText("2.0000");
                ((TextField) findNode(view.get(), "purchase-receive-batch-305")).setText("BATCH-305");
                ((DatePicker) findNode(view.get(), "purchase-receive-expiry-305"))
                        .setValue(LocalDate.of(2027, 6, 30));

                PauseTransition confirm = new PauseTransition(Duration.millis(150));
                confirm.setOnFinished(event -> Window.getWindows().stream()
                        .filter(window -> window.isShowing() && window != mainStage.get())
                        .filter(window -> window instanceof Stage)
                        .map(window -> (Stage) window)
                        .map(Stage::getScene)
                        .filter(scene -> scene != null && scene.getRoot() instanceof DialogPane)
                        .map(scene -> (DialogPane) scene.getRoot())
                        .map(pane -> pane.lookupButton(javafx.scene.control.ButtonType.OK))
                        .filter(Button.class::isInstance)
                        .map(Button.class::cast)
                        .findFirst()
                        .ifPresent(Button::fire));
                confirm.play();
                findButton(view.get(), "Receive stock").fire();
            });
            runOnFxThread(() -> assertTrue(submittedReceipt.get() != null));
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> items = (List<Map<String, Object>>) submittedReceipt.get().get("items");
            assertEquals(1, items.size());
            assertEquals(305L, items.get(0).get("purchaseItemId"));
            assertEquals(new java.math.BigDecimal("2.0000"), items.get(0).get("receivedQuantity"));
            assertEquals("BATCH-305", items.get(0).get("batchNumber"));
            assertEquals("2027-06-30", items.get(0).get("expiryDate"));
        } finally {
            runOnFxThread(mainStage.get()::close);
        }
    }

    private static Node findNode(Parent parent, String id) {
        if (id.equals(parent.getId()) || parent.getClass().getSimpleName().equals(id)) return parent;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) return child;
            if (child instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Button findButton(Parent parent, String text) {
        if (parent instanceof Button button && text.equals(button.getText())) return button;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Parent nested) {
                Button found = findButton(nested, text);
                if (found != null) return found;
            }
        }
        return null;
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
