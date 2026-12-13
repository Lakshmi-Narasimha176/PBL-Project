package com.smartstock.desktop.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.ui.DashboardView;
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
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SettingsLiveE2ETest {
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
    void savesThroughDesktopAndReloadsAfterFreshApplicationSession() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String identity = UUID.randomUUID().toString();
        String email = "desktop-settings-" + identity + "@example.test";
        String savedEmail = "desktop-settings-saved-" + identity + "@example.test";
        BackendApiClient firstSession = client();
        ShopProfile initial = firstSession.register(new OwnerRegistrationRequest(
                "Desktop Settings Shop", "1 Desktop Test Road", "Desktop Settings Owner",
                email, PASSWORD, PASSWORD)).get(15, TimeUnit.SECONDS);
        LiveScreen first = dashboard(firstSession, initial);
        DashboardView firstDashboard = first.dashboard();
        openSettings(firstDashboard);
        awaitFx(() -> "Desktop Settings Shop".equals(text(firstDashboard, "settings-profile-shopName")));

        runOnFxThread(() -> {
            ((Button) findNode(firstDashboard, "settings-profile-edit")).fire();
            setField(firstDashboard, "shopName", "Desktop Settings Persisted");
            setField(firstDashboard, "ownerName", "Updated Desktop Owner");
            setField(firstDashboard, "phoneNumber", "9876543214");
            setField(firstDashboard, "emailAddress", savedEmail);
            setField(firstDashboard, "shopCategory", "Retail");
            setField(firstDashboard, "fullAddress", "42 Desktop Verification Road");
            setField(firstDashboard, "city", "Pune");
            setField(firstDashboard, "state", "Maharashtra");
            setField(firstDashboard, "pinCode", "411001");
            ((Button) findNode(firstDashboard, "settings-profile-save")).fire();
        });
        awaitFx(() -> "Desktop Settings Persisted".equals(text(firstDashboard, "settings-profile-shopName"))
                && ((Button) findNode(firstDashboard, "settings-profile-edit")).isVisible());
        runOnFxThread(() -> {
            firstDashboard.close();
            first.stage().close();
        });

        BackendApiClient restartedSession = client();
        ShopProfile restartedProfile = restartedSession.login(
                new com.smartstock.desktop.api.LoginRequest(savedEmail, PASSWORD))
                .get(15, TimeUnit.SECONDS);
        LiveScreen restarted = dashboard(restartedSession, restartedProfile);
        DashboardView restartedDashboard = restarted.dashboard();
        openSettings(restartedDashboard);
        awaitFx(() -> "Desktop Settings Persisted".equals(text(restartedDashboard, "settings-profile-shopName")));
        assertEquals("Updated Desktop Owner", text(restartedDashboard, "settings-profile-ownerName"));
        assertEquals(savedEmail,
                text(restartedDashboard, "settings-profile-emailAddress"));
        assertEquals("42 Desktop Verification Road", text(restartedDashboard, "settings-profile-fullAddress"));

        runOnFxThread(() -> {
            restartedDashboard.close();
            restarted.stage().close();
            restartedSession.logout();
        });
    }

    private static BackendApiClient client() {
        return new BackendApiClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
    }

    private static LiveScreen dashboard(BackendApiClient api, ShopProfile profile) throws Exception {
        AtomicReference<LiveScreen> result = new AtomicReference<>();
        runOnFxThread(() -> {
            Stage stage = new Stage();
            DashboardView view = new DashboardView(api, profile, () -> { });
            stage.setScene(new Scene(view, 1600, 1000));
            stage.show();
            view.start();
            result.set(new LiveScreen(stage, view));
        });
        assertNotNull(result.get());
        return result.get();
    }

    private record LiveScreen(Stage stage, DashboardView dashboard) { }

    private static void openSettings(DashboardView dashboard) throws Exception {
        runOnFxThread(() -> ((Button) findNode(dashboard, "workspace-nav-settings")).fire());
    }

    private static void setField(DashboardView root, String field, String value) {
        ((TextField) findNode(root, "settings-profile-" + field)).setText(value);
    }

    private static String text(DashboardView root, String id) {
        Node node = root.lookup("#" + id);
        return node instanceof TextField field ? field.getText() : null;
    }

    private static Node findNode(Parent root, String id) {
        Node found = root.lookup("#" + id);
        if (found == null) {
            throw new IllegalStateException("Could not find JavaFX node " + id);
        }
        return found;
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
        if (failure.get() != null) {
            throw new AssertionError(failure.get());
        }
    }
}
