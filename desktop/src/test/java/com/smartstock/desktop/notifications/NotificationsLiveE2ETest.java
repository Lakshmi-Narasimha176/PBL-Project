package com.smartstock.desktop.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.NotificationInfo;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.notifications.ui.NotificationsCentreView;
import com.smartstock.desktop.ui.DashboardView;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class NotificationsLiveE2ETest {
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
    void displaysGeneratedLowStockEventAndPersistsReadStatus() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String identity = UUID.randomUUID().toString();
        BackendApiClient api = new BackendApiClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
        ShopProfile shop = api.register(new OwnerRegistrationRequest("Notifications Test " + identity,
                "1 Notification Test Road", "Notifications Test Owner",
                "desktop-notifications-" + identity + "@example.test", PASSWORD, PASSWORD))
                .get(15, TimeUnit.SECONDS);
        ProductInfo product = api.createProduct(new CreateProductRequest(
                "Low Stock Event " + identity, "NS-" + identity.substring(0, 8),
                "Verification", "pcs", new BigDecimal("10.00"), new BigDecimal("20.00"),
                new BigDecimal("5.0000"), new BigDecimal("2.0000"))).get(15, TimeUnit.SECONDS);
        NotificationInfo event = api.listNotifications(0, 20, "LOW_STOCK", null,
                false, false, product.name()).get(15, TimeUnit.SECONDS).content().stream()
                .filter(item -> product.id().equals(item.relatedEntityId()))
                .findFirst().orElseThrow();
        assertEquals("LOW_STOCK", event.type());
        assertEquals("WARNING", event.severity());
        assertEquals(null, event.readAt());

        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<DashboardView> dashboardRef = new AtomicReference<>();
        runOnFxThread(() -> {
            Stage stage = new Stage();
            DashboardView dashboard = new DashboardView(api, shop, () -> { });
            stage.setScene(new Scene(dashboard, 1600, 1000));
            stage.show();
            dashboard.start();
            stageRef.set(stage);
            dashboardRef.set(dashboard);
        });
        DashboardView dashboard = dashboardRef.get();
        Stage stage = stageRef.get();
        runOnFxThread(() -> ((Button) requireNode(dashboard, "workspace-nav-notifications")).fire());
        awaitNotificationLoad(dashboard);
        assertEquals("Saved notifications · refreshed",
                labelText(dashboard, "notifications-data-status"));
        assertEquals("1", labelText(dashboard, "notifications-total"));
        NotificationsCentreView notifications = (NotificationsCentreView) requireNode(dashboard, "notifications-root");
        assertTrue(notifications.notificationService().notifications().stream()
                .anyMatch(item -> event.id().toString().equals(item.id())));
        assertNotNull(findNode(dashboard, "notifications-card-" + event.id()),
                "Loaded notifications: " + notifications.notificationService().notifications());
        assertNotNull(findNode(dashboard, "notification-mark-read-" + event.id()),
                "Rendered IDs: " + nodeIds(dashboard));
        assertEquals("1", labelText(dashboard, "notifications-unread"));
        assertEquals("Unread", labelText(dashboard, "notifications-detail-status"));
        runOnFxThread(() -> ((Button) requireNode(dashboard, "notification-mark-read-" + event.id())).fire());
        NotificationInfo persisted = awaitReadStatus(api, event.id());
        runOnFxThread(() -> ((Button) requireNode(dashboard, "notifications-refresh")).fire());
        awaitFx(() -> "Read".equals(labelText(dashboard, "notifications-detail-status"))
                && "0".equals(labelText(dashboard, "notifications-unread")));

        assertEquals("0", Long.toString(api.notificationSummary().get(15, TimeUnit.SECONDS)
                .unreadNotifications()));
        runOnFxThread(() -> {
            dashboard.close();
            stage.close();
            api.logout();
        });
    }

    private static String labelText(Parent root, String id) {
        Node node = requireNode(root, id);
        return node instanceof Label label ? label.getText() : "";
    }

    private static Node requireNode(Parent root, String id) {
        Node node = findNode(root, id);
        if (node == null) throw new IllegalStateException("Could not find JavaFX node " + id);
        return node;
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

    private static String nodeIds(Parent parent) {
        return parent.getChildrenUnmodifiable().stream().map(child ->
                child.getId() == null ? child.getClass().getSimpleName() : child.getId())
                .toList().toString();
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

    private static void awaitNotificationLoad(DashboardView dashboard) throws Exception {
        AtomicReference<String> status = new AtomicReference<>("");
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            runOnFxThread(() -> status.set(labelText(dashboard, "notifications-data-status")));
            if (status.get().endsWith("refreshed") || status.get().startsWith("Could not load")) return;
            Thread.sleep(50);
        }
        assertTrue(false, "Notification UI did not finish loading: " + status.get());
    }

    private static NotificationInfo awaitReadStatus(BackendApiClient api, Long notificationId) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        NotificationInfo result = null;
        while (System.nanoTime() < deadline) {
            result = api.getNotification(notificationId).get(5, TimeUnit.SECONDS);
            if (result.readAt() != null) return result;
            Thread.sleep(100);
        }
        assertNotNull(result == null ? null : result.readAt(), "The UI read action was not persisted.");
        throw new AssertionError("Unreachable");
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
