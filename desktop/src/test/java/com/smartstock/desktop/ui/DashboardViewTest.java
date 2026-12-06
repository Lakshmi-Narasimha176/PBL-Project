package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.ReportsInfo;
import com.smartstock.desktop.settings.model.ApplicationSettings.Theme;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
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
                        if (method.getName().equals("listProducts")) return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.<ProductInfo>of());
                        if (method.getName().equals("listSuppliers")) return java.util.concurrent.CompletableFuture.completedFuture(java.util.List.of());
                        if (method.getName().equals("listNotifications")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new com.smartstock.desktop.api.NotificationPage(java.util.List.of(), 0L, 0, 0, 20, null));
                        if (method.getName().equals("notificationSummary")) return java.util.concurrent.CompletableFuture.completedFuture(
                                new com.smartstock.desktop.api.NotificationSummary(0, 0, 0, 0));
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
                        "workspace-nav-reports", "workspace-nav-ai-insights",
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
                assertTrue(hasText(dashboard, "Purchases workspace"));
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
