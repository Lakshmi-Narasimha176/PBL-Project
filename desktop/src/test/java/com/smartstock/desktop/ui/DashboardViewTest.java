package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.DashboardInfo;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.ReportsInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.smartstock.desktop.settings.model.ApplicationSettings.Theme;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DashboardViewTest {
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
    void overviewRendersLiveSummaryRecentActivityAndAlerts() throws Exception {
        DashboardInfo data = new DashboardInfo(
                new DashboardInfo.Inventory(12, new java.math.BigDecimal("25.5"),
                        new java.math.BigDecimal("18450.75"), new java.math.BigDecimal("27100.00"),
                        3, 1, 1, java.util.List.of()),
                new DashboardInfo.Sales(new java.math.BigDecimal("1200.50"), 4,
                        new java.math.BigDecimal("8200.00"), new java.math.BigDecimal("300.125"),
                        new java.math.BigDecimal("7000.00")),
                new DashboardInfo.Purchases(new java.math.BigDecimal("430.25"),
                        java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, 0, 0, 0, java.util.List.of()),
                java.util.List.of(new DashboardInfo.LowStockItem(7L, "Rice", "RICE-1",
                        java.math.BigDecimal.ONE, new java.math.BigDecimal("5"), false,
                        new java.math.BigDecimal("4"))),
                java.util.List.of(new DashboardInfo.RecentTransaction(9L, "SALE", java.time.Instant.now(),
                        "Rice", java.math.BigDecimal.ONE, new java.math.BigDecimal("120.50"), "COMPLETED")),
                java.util.List.of(new DashboardInfo.Alert("stock-7", "HIGH", "Low stock: Rice",
                        "Available 1; minimum threshold 5.", "View product", "/products/7")),
                new DashboardInfo.BusinessSummary("Sales summary.", "Inventory summary.",
                        "Purchase summary.", "Best seller summary."),
                java.util.List.of(
                        new DashboardInfo.DailyMetric(LocalDate.now().minusDays(1),
                                new java.math.BigDecimal("42.50"), 2),
                        new DashboardInfo.DailyMetric(LocalDate.now(),
                                new java.math.BigDecimal("1200.50"), 4)),
                java.util.List.of(
                        new DashboardInfo.DailyMetric(LocalDate.now().minusDays(1),
                                new java.math.BigDecimal("15.25"), 1),
                        new DashboardInfo.DailyMetric(LocalDate.now(),
                                java.math.BigDecimal.ZERO, 0)),
                java.util.List.of(), java.util.List.of());
        List<Integer> requestedRanges = new ArrayList<>();
        BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) ->
                        method.getName().equals("dashboard")
                                ? dashboardResponse(data, requestedRanges, args) : null);
        AtomicReference<DashboardView> view = new AtomicReference<>();
        AtomicReference<Stage> stage = new AtomicReference<>();
        runOnFxThread(() -> {
            DashboardView dashboard = new DashboardView(api,
                    new ShopProfile(1L, "Owner", "owner@example.com", 1L, "Green Basket", "Pune"), () -> {});
            view.set(dashboard);
            Stage window = new Stage();
            window.setScene(new Scene(dashboard, 1200, 900));
            window.show();
            window.getScene().getRoot().applyCss();
            window.getScene().getRoot().layout();
            stage.set(window);
        });
        try {
            runOnFxThread(() -> {
                DashboardView dashboard = view.get();
                assertEquals("12", ((Label) findNode(dashboard, "dashboard-value-products")).getText());
                assertEquals("₹18,450.75", ((Label) findNode(dashboard, "dashboard-value-inventory-value")).getText());
                assertEquals("₹1,200.50", ((Label) findNode(dashboard, "dashboard-value-sales-today")).getText());
                assertEquals("₹430.25", ((Label) findNode(dashboard, "dashboard-value-purchases-today")).getText());
                assertEquals("3", ((Label) findNode(dashboard, "dashboard-value-low-stock")).getText());
                assertEquals("1", ((Label) findNode(dashboard, "dashboard-value-out-of-stock")).getText());
                assertTrue(hasText(dashboard, "SALE · Rice · ₹120.50 · COMPLETED"));
                assertTrue(hasText(dashboard, "Low stock: Rice — Available 1; minimum threshold 5."));
                assertTrue(((Label) findNode(dashboard, "dashboard-status")).getText().contains("Updated"));
                assertNotNull(findNode(dashboard, "dashboard-sales-trend"));
                assertNotNull(findNode(dashboard, "dashboard-purchase-trend"));
                assertNotNull(findNode(dashboard, "dashboard-sales-purchases-trend"));
                assertEquals(2, ((javafx.scene.chart.LineChart<?, ?>)
                        findNode(dashboard, "dashboard-sales-purchases-trend")).getData().size());
                assertEquals(java.util.List.of(30), requestedRanges);
                ((ComboBox<Integer>) findNode(dashboard, "dashboard-chart-range")).setValue(7);
                assertEquals(java.util.List.of(30, 7), requestedRanges);
                ((Button) findNode(dashboard, "dashboard-refresh")).fire();
                assertEquals(java.util.List.of(30, 7, 7), requestedRanges);
            });
        } finally {
            runOnFxThread(() -> {
                view.get().close();
                stage.get().close();
            });
        }
    }

    private static java.util.concurrent.CompletableFuture<DashboardInfo> dashboardResponse(
            DashboardInfo data, List<Integer> ranges, Object[] args) {
        ranges.add((Integer) args[0]);
        return java.util.concurrent.CompletableFuture.completedFuture(data);
    }

    @Test
    void overviewShowsBackendFailureInsteadOfSampleMetrics() throws Exception {
        BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) ->
                        method.getName().equals("dashboard")
                                ? java.util.concurrent.CompletableFuture.failedFuture(
                                        new com.smartstock.desktop.api.ApiException(503, "UNAVAILABLE", "Backend unavailable"))
                                : null);
        AtomicReference<DashboardView> view = new AtomicReference<>();
        AtomicReference<Stage> stage = new AtomicReference<>();
        runOnFxThread(() -> {
            DashboardView dashboard = new DashboardView(api,
                    new ShopProfile(1L, "Owner", "owner@example.com", 1L, "Green Basket", "Pune"), () -> {});
            view.set(dashboard);
            Stage window = new Stage();
            window.setScene(new Scene(dashboard, 1200, 900));
            window.show();
            window.getScene().getRoot().applyCss();
            window.getScene().getRoot().layout();
            stage.set(window);
        });
        try {
            runOnFxThread(() -> {
                assertEquals("--", ((Label) findNode(view.get(), "dashboard-value-products")).getText());
                assertTrue(((Label) findNode(view.get(), "dashboard-status")).getText()
                        .contains("Backend unavailable"));
            });
        } finally {
            runOnFxThread(() -> {
                view.get().close();
                stage.get().close();
            });
        }
    }

    @Test
    void routesExistingAndIntegratedModulesWithoutReplacingTheApplicationShell() throws Exception {
        runOnFxThread(() -> {
            BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                    BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) -> {
                        if (method.getName().equals("reports")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new ReportsInfo((java.time.Instant) args[0], (java.time.Instant) args[1],
                                        new ReportsInfo.Sales(java.math.BigDecimal.ZERO, 0, java.util.List.of(),
                                                java.util.List.of(), java.util.List.of()),
                                        new ReportsInfo.Purchases(java.math.BigDecimal.ZERO, 0, java.util.List.of(),
                                                java.util.List.of()), false, "Unavailable"));
                        if (method.getName().equals("dashboard")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new DashboardInfo(
                                        new DashboardInfo.Inventory(0, java.math.BigDecimal.ZERO,
                                                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                                                0, 0, 0, java.util.List.of()),
                                        new DashboardInfo.Sales(java.math.BigDecimal.ZERO, 0,
                                                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                                                java.math.BigDecimal.ZERO),
                                        new DashboardInfo.Purchases(java.math.BigDecimal.ZERO,
                                                java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO,
                                                0, 0, 0, java.util.List.of()),
                                        java.util.List.of(), java.util.List.of(), java.util.List.of(),
                                        new DashboardInfo.BusinessSummary("", "", "", ""),
                                        java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of()));
                        if (method.getName().equals("listProducts")) return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.<ProductInfo>of());
                        if (method.getName().equals("listSuppliers")) return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.of());
                        if (method.getName().equals("listNotifications")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new com.smartstock.desktop.api.NotificationPage(java.util.List.of(), 0L, 0, 0, 20, null));
                        if (method.getName().equals("shopProfile")
                                || method.getName().equals("updateShopProfile")) {
                            return java.util.concurrent.CompletableFuture.failedFuture(
                                    new com.smartstock.desktop.api.ApiException(
                                            503, "UNAVAILABLE", "Shop profile unavailable"));
                        }
                        if (method.getName().equals("notificationSummary")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new com.smartstock.desktop.api.NotificationSummary(0, 0, 0, 0));
                        if (method.getName().equals("purchases")) {
                            ObjectNode response = new ObjectMapper().createObjectNode();
                            response.putArray("content");
                            return java.util.concurrent.CompletableFuture.completedFuture(response);
                        }
                        return null;
                    });
            DashboardView dashboard = new DashboardView(
                    api,
                    new ShopProfile(1L, "Aarav Sharma", "aarav@example.com",
                            1L, "Green Basket Market", "Pune"),
                    () -> {
                    });
            Stage stage = new Stage();
            Scene scene = new Scene(dashboard, 1480, 960);
            scene.getStylesheets().add(DashboardView.class
                    .getResource("/com/smartstock/desktop/application.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            try {
                for (String id : new String[]{
                        "workspace-nav-overview", "workspace-nav-products-inventory",
                        "workspace-nav-sales", "workspace-nav-purchases", "workspace-nav-suppliers",
                        "workspace-nav-supplier-quotes",
                        "workspace-nav-reports", "workspace-nav-ai-insights",
                        "workspace-nav-festivals", "workspace-nav-market-prices",
                        "workspace-nav-notifications", "workspace-nav-settings"}) {
                    assertNotNull(findNode(dashboard, id), "Missing navigation item " + id);
                }

                ((Button) findNode(dashboard, "workspace-nav-suppliers")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNotNull(findNode(dashboard, "supplier-root"));
                assertNotNull(findNode(dashboard, "supplier-add-button"));
                ((Button) findNode(dashboard, "supplier-nav-list")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNotNull(findNode(dashboard, "supplier-table"));
                ((TextField) findNode(dashboard, "supplier-search")).setText("Aarav");
                assertEquals(0, ((javafx.scene.control.TableView<?>)
                        findNode(dashboard, "supplier-table")).getItems().size());

                ((Button) findNode(dashboard, "workspace-nav-notifications")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNotNull(findNode(dashboard, "notifications-root"));
                TextField notificationSearch = (TextField) findNode(dashboard, "notifications-search");
                notificationSearch.setText("milk");
                assertTrue(((com.smartstock.desktop.notifications.ui.NotificationsCentreView)
                        findNode(dashboard, "notifications-root")).notificationService().isRemote());

                ((Button) findNode(dashboard, "workspace-nav-settings")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNotNull(findNode(dashboard, "settings-root"));
                ((Button) findNode(dashboard, "settings-nav-appearance")).fire();
                ((RadioButton) findNode(dashboard, "settings-theme-light")).fire();
                assertTrue(dashboard.getStyleClass().contains("app-shell"));
                assertEquals(Theme.LIGHT, ((com.smartstock.desktop.settings.ui.SettingsView)
                        findNode(dashboard, "settings-root")).settingsService().settings().getTheme());
                ((Button) findNode(dashboard, "workspace-nav-overview")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertNotNull(findNode(dashboard, "workspace-nav-settings"));
                ((Button) findNode(dashboard, "workspace-nav-settings")).fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                assertTrue(dashboard.getStyleClass().contains("app-shell"));
                assertNotNull(findNode(dashboard, "settings-root"));

                ((Button) findNode(dashboard, "workspace-nav-purchases")).fire();
                assertNotNull(findNode(dashboard, "desktop-purchases-root"));
                assertTrue(hasText(dashboard, "Purchases"));
                ((Button) findNode(dashboard, "workspace-nav-reports")).fire();
                assertTrue(hasText(dashboard, "Reports"));
            } finally {
                dashboard.close();
                stage.close();
            }
        });
    }

    private static Node findNode(Parent parent, String id) {
        if (id.equals(parent.getId())) {
            return parent;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) {
                return child;
            }
            if (child instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean hasText(Parent parent, String text) {
        if (parent instanceof Label label && text.equals(label.getText())) {
            return true;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (child instanceof Parent nested && hasText(nested, text)) {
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
        if (failure.get() != null) {
            if (failure.get() instanceof Exception exception) {
                throw exception;
            }
            if (failure.get() instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(failure.get());
        }
    }
}
