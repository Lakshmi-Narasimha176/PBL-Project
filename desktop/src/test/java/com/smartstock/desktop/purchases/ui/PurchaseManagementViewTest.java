package com.smartstock.desktop.purchases.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.PurchaseInfo;
import com.smartstock.desktop.api.PurchasePage;
import com.smartstock.desktop.api.PurchaseSummary;
import com.smartstock.desktop.api.ReceivePurchaseRequest;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PurchaseManagementViewTest {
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
    void loadsTableAndAppliesFiltersSearchAndPagination() throws Exception {
        record Query(int page, String search, String status, String payment) { }
        List<Query> queries = new ArrayList<>();
        BackendApi api = (BackendApi) Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[]{BackendApi.class}, (proxy, method, args) -> {
                    if ("listPurchases".equals(method.getName())) {
                        int page = (int) args[0];
                        String search = (String) args[2];
                        String status = (String) args[3];
                        String payment = (String) args[4];
                        queries.add(new Query(page, search, status, payment));
                        List<PurchaseSummary> items = List.of(new PurchaseSummary(
                                10L + page, "Aarav Foods", "INV-" + (10 + page),
                                Instant.parse("2026-12-05T10:00:00Z"), 2L,
                                new BigDecimal("10"), new BigDecimal("450.00"), "UNPAID", "ORDERED"));
                        return CompletableFuture.completedFuture(
                                new PurchasePage(items, page, 20, 25L, 2, page >= 1));
                    }
                    return null;
                });

        AtomicReference<PurchaseManagementView> viewRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        runOnFxThread(() -> {
            PurchaseManagementView view = new PurchaseManagementView(api);
            viewRef.set(view);
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 1100, 720));
            stage.show();
            stageRef.set(stage);
        });
        awaitFxQueue();

        try {
            runOnFxThread(() -> {
                PurchaseManagementView view = viewRef.get();
                TableView<?> table = (TableView<?>) findNode(view, "purchase-table");
                assertNotNull(table);
                assertEquals(1, table.getItems().size());
                assertTrue(findNode(view, "purchase-prev-page").isDisabled());
                assertFalse(findNode(view, "purchase-next-page").isDisabled());

                ((Button) findNode(view, "purchase-next-page")).fire();
            });
            awaitFxQueue();

            runOnFxThread(() -> {
                PurchaseManagementView view = viewRef.get();
                assertFalse(findNode(view, "purchase-prev-page").isDisabled());
                assertTrue(findNode(view, "purchase-next-page").isDisabled());
                assertEquals("Page 2 of 2", ((Label) findNode(view, "purchase-page-label")).getText());

                ((TextField) findNode(view, "purchase-search")).setText("Aarav");
                @SuppressWarnings("unchecked")
                ComboBox<String> status = (ComboBox<String>) findNode(view, "purchase-status-filter");
                status.setValue("ORDERED");
                ((Button) findNode(view, "purchase-search-button")).fire();
            });
            awaitFxQueue();

            runOnFxThread(() -> {
                Query last = queries.getLast();
                assertEquals(0, last.page());
                assertEquals("Aarav", last.search());
                assertEquals("ORDERED", last.status());
                ((Button) findNode(viewRef.get(), "purchase-clear-button")).fire();
            });
            awaitFxQueue();

            runOnFxThread(() -> {
                Query cleared = queries.getLast();
                assertEquals(0, cleared.page());
                assertEquals(null, cleared.search());
                assertEquals(null, cleared.status());
                assertEquals(null, cleared.payment());
            });
        } finally {
            runOnFxThread(() -> stageRef.get().close());
        }
    }

    @Test
    void displaysErrorMessageWhenLoadingPurchasesFails() throws Exception {
        BackendApi api = (BackendApi) Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[]{BackendApi.class}, (proxy, method, args) ->
                        "listPurchases".equals(method.getName())
                                ? CompletableFuture.failedFuture(new IllegalStateException("Backend offline"))
                                : null);

        AtomicReference<PurchaseManagementView> viewRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        runOnFxThread(() -> {
            PurchaseManagementView view = new PurchaseManagementView(api);
            viewRef.set(view);
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 900, 600));
            stage.show();
            stageRef.set(stage);
        });
        awaitFxQueue();

        try {
            runOnFxThread(() -> {
                PurchaseManagementView view = viewRef.get();
                assertTrue(hasTextContaining(view, "Failed to load: Backend offline"));
                assertTrue(findNode(view, "purchase-prev-page").isDisabled());
                assertTrue(findNode(view, "purchase-next-page").isDisabled());
            });
        } finally {
            runOnFxThread(() -> stageRef.get().close());
        }
    }

    @Test
    void cumulativeReceiveMathAddsNewDeliveryToAlreadyReceivedQuantity() throws Exception {
        PurchaseInfo.Item partiallyReceived = new PurchaseInfo.Item(
                101L, 7L, "Basmati Rice", "RICE-1", 1,
                new BigDecimal("10"), new BigDecimal("4"), new BigDecimal("6"),
                "kg", new BigDecimal("50.00"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new BigDecimal("500.00"));

        runOnFxThread(() -> {
            ReceivePurchaseRequest.Item reqItem = PurchaseManagementView.buildCumulativeReceiveItem(
                    partiallyReceived, new BigDecimal("2.5"), "B-2026", LocalDate.of(2027, 3, 15));
            assertEquals(101L, reqItem.purchaseItemId());
            assertEquals(0, new BigDecimal("6.5").compareTo(reqItem.receivedQuantity()));
            assertEquals("B-2026", reqItem.batchNumber());
            assertEquals(LocalDate.of(2027, 3, 15), reqItem.expiryDate());

            assertThrows(IllegalArgumentException.class, () ->
                    PurchaseManagementView.buildCumulativeReceiveItem(
                            partiallyReceived, new BigDecimal("7"), null, null));
            assertThrows(IllegalArgumentException.class, () ->
                    PurchaseManagementView.buildCumulativeReceiveItem(
                            partiallyReceived, BigDecimal.ZERO, null, null));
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

    private static boolean hasTextContaining(Parent parent, String needle) {
        if (parent instanceof Label label && label.getText() != null && label.getText().contains(needle)) {
            return true;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Parent nested && hasTextContaining(nested, needle)) {
                return true;
            }
        }
        return false;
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
