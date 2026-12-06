package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleItemResponse;
import com.smartstock.desktop.api.SaleResponse;
import com.smartstock.desktop.api.SalesPageResponse;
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
import javafx.scene.control.ListView;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ScrollPane;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
            viewRef[0] = new BillingView(testApi(new AtomicInteger(), new AtomicInteger()),
                    new ShopProfile(1L, "Owner", "owner@example.com", 2L, "Shop", "Town"));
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
    void uncertainSaleLocksBillingUntilHistoryIsReviewedAndFreshBillIsExplicitlyAcknowledged() throws Exception {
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
            ((TextField) findNode(dashboard, "billing-tax-rate-input")).setText("0");
            addProduct.fire();
            ((TextField) findNode(dashboard, "billing-amount-received")).setText("10");
            ((Button) findNode(dashboard, "billing-complete-sale")).fire();
        });
        awaitFxQueue();

        runOnFxThread(() -> {
            assertEquals(1, postCalls.get());
            assertTrue(findNode(dashboard, "billing-complete-sale").isDisabled());
            assertTrue(findNode(dashboard, "billing-new-bill").isDisabled());
            assertTrue(findNode(dashboard, "billing-clear-cart").isDisabled());
            assertTrue(findNode(dashboard, "billing-cart-table").isDisabled());
            assertTrue(findNode(dashboard, "billing-discount-input").isDisabled());
            assertTrue(findNode(dashboard, "billing-tax-rate-input").isDisabled());
            assertTrue(findNode(dashboard, "billing-payment-method").isDisabled());
            assertTrue(findNode(dashboard, "billing-amount-received").isDisabled());
            assertTrue(findNode(dashboard, "billing-add-product-5").isDisabled());
            assertTrue(findNode(dashboard, "billing-uncertain-recovery-panel").isVisible());
            assertFalse(findNode(dashboard, "billing-check-sales-history").isDisabled());
            assertTrue(findNode(dashboard, "billing-acknowledge-history").isDisabled());
        });

        runOnFxThread(() -> ((Button) findNode(dashboard, "billing-check-sales-history")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertEquals(1, historyCalls.get());
            assertTrue(findNode(dashboard, "billing-acknowledge-history").isDisabled());
            assertTrue(((Label) findNode(dashboard, "billing-history-status")).getText()
                    .contains("Could not load Sales History"));
        });

        runOnFxThread(() -> ((Button) findNode(dashboard, "billing-check-sales-history")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertEquals(2, historyCalls.get());
            assertTrue(findNode(dashboard, "billing-acknowledge-history").isDisabled());
            assertTrue(((Label) findNode(dashboard, "billing-history-status")).getText()
                    .contains("incomplete data"));
        });

        runOnFxThread(() -> ((Button) findNode(dashboard, "billing-check-sales-history")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertEquals(3, historyCalls.get());
            assertEquals(1, ((ListView<?>) findNode(dashboard, "billing-sales-history-list")).getItems().size());
            assertTrue(findNode(dashboard, "billing-acknowledge-history").isDisabled());
            assertFalse(findNode(dashboard, "billing-history-older").isDisabled());
            String details = nodeText(findNode(dashboard, "billing-selected-sale-details"));
            assertTrue(details.contains("Sale ID: 77"));
            assertTrue(details.contains("Sale date and time:"));
            assertTrue(details.contains("Product: Green Tea"));
            assertTrue(details.contains("Quantity: 2 box"));
            assertTrue(details.contains("Unit price: \u20B95.00"));
            assertTrue(details.contains("Subtotal: \u20B910.0000"));
            assertTrue(details.contains("Discount: \u20B91.0000"));
            assertTrue(details.contains("Tax (5%): \u20B90.4500"));
            assertTrue(details.contains("Grand total: \u20B99.4500"));
            assertTrue(details.contains("Payment method: UPI"));
        });
        runOnFxThread(() -> ((Button) findNode(dashboard, "billing-history-older")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertEquals(4, historyCalls.get());
            assertEquals("Page 2 of 2", ((Label) findNode(dashboard, "billing-history-page-label")).getText());
            assertFalse(findNode(dashboard, "billing-acknowledge-history").isDisabled());
        });

        runOnFxThread(() -> ((Button) findNode(dashboard, "workspace-nav-overview")).fire());
        runOnFxThread(() -> ((Button) findNode(dashboard, "workspace-nav-sales")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertNotNull(findNode(dashboard, "billing-uncertain-recovery-panel"));
            assertFalse(findNode(dashboard, "billing-acknowledge-history").isDisabled());
        });

        runOnFxThread(() -> ((Button) findNode(dashboard, "billing-acknowledge-history")).fire());
        awaitFxQueue();
        runOnFxThread(() -> {
            assertFalse(findNode(dashboard, "billing-uncertain-recovery-panel").isVisible());
            assertFalse(findNode(dashboard, "billing-new-bill").isDisabled());
            assertFalse(findNode(dashboard, "billing-add-product-5").isDisabled());
            assertEquals(0, ((TableView<?>) findNode(dashboard, "billing-cart-table")).getItems().size());
            assertEquals(1, postCalls.get(), "Recovery must never retry the original sale POST.");
        });

        runOnFxThread(() -> {
            dashboard.close();
            stageRef.get().close();
        });
    }

    private static BackendApi testApi(AtomicInteger postCalls, AtomicInteger historyCalls) {
        ProductInfo product = new ProductInfo(5L, "Tea", "TEA-5", "Drinks", "box",
                BigDecimal.ONE, new BigDecimal("10.00"), BigDecimal.ONE, true, new BigDecimal("10"), false);
        SaleResponse uncertainSuccess = new SaleResponse(77L, null, new BigDecimal("10.0000"),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("10.0000"), "CASH",
                List.of(new SaleItemResponse(5L, "Tea", 1, BigDecimal.ONE, "box",
                        new BigDecimal("10.00"), new BigDecimal("10.0000"))));
        SaleResponse historySale = new SaleResponse(77L, Instant.now(), new BigDecimal("10.0000"),
                new BigDecimal("1.0000"), new BigDecimal("5"), new BigDecimal("0.4500"),
                new BigDecimal("9.4500"), "UPI", List.of(new SaleItemResponse(5L, "Green Tea", 1,
                        new BigDecimal("2"), "box", new BigDecimal("5.00"), new BigDecimal("10.0000"))));
        SalesPageResponse history = new SalesPageResponse(List.of(historySale), null,
                1, 1, 100, 0, 1, true, true, false);
        SaleResponse malformedHistorySale = new SaleResponse(77L, null, new BigDecimal("10.0000"),
                new BigDecimal("1.0000"), new BigDecimal("5"), new BigDecimal("0.4500"),
                new BigDecimal("9.4500"), "UPI", historySale.items());
        return (BackendApi) Proxy.newProxyInstance(BackendApi.class.getClassLoader(),
                new Class<?>[]{BackendApi.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "listProducts" -> CompletableFuture.completedFuture(List.of(product));
                    case "createSale" -> {
                        postCalls.incrementAndGet();
                        yield CompletableFuture.completedFuture(uncertainSuccess);
                    }
                    case "listSales" -> {
                        int call = historyCalls.incrementAndGet();
                        if (call == 1) {
                            yield CompletableFuture.failedFuture(new IllegalStateException("history unavailable"));
                        }
                        int requestedPage = (int) args[0];
                        if (call == 2) {
                            yield CompletableFuture.completedFuture(new SalesPageResponse(
                                    List.of(malformedHistorySale), null, 1, 1, 100, 0, 1, true, true, false));
                        }
                        yield CompletableFuture.completedFuture(new SalesPageResponse(history.content(), null,
                                101, 2, 100, requestedPage, 1, requestedPage == 0, requestedPage == 1, false));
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

    private static String nodeText(Node node) {
        StringBuilder text = new StringBuilder();
        if (node instanceof Label label) text.append(label.getText()).append('\n');
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) text.append(nodeText(child));
        }
        return text.toString();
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
