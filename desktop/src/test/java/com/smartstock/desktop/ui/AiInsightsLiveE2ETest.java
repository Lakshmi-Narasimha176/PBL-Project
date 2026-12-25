package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.config.ApplicationConfig;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Labeled;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class AiInsightsLiveE2ETest {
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
    void ownerWorkspaceLoadsRecommendationsFromLiveBackendAndAiService() throws Exception {
        BackendApiClient api = new BackendApiClient(HttpClient.newHttpClient(),
                new ApplicationConfig(URI.create("http://127.0.0.1:8080")));
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        api.register(new OwnerRegistrationRequest("AI screen test " + suffix, "Isolated AI screen address",
                "Synthetic AI screen owner", "ai-screen-" + suffix + "@example.test",
                "TestOnly!Pass1234", "TestOnly!Pass1234")).join();
        api.createProduct(new CreateProductRequest("AI screen rice " + suffix, "AI-SCREEN-" + suffix,
                "Test", "kg", new BigDecimal("2.0000"), new BigDecimal("4.0000"),
                new BigDecimal("5.0000"), new BigDecimal("2.0000"))).join();

        AtomicReference<AiInsightsView> viewRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        runOnFxThread(() -> {
            AiInsightsView view = new AiInsightsView(api);
            viewRef.set(view);
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 1450, 950));
            stage.show();
            view.start();
            stageRef.set(stage);
        });

        try {
            await(() -> onFxValue(() -> {
                String text = visibleText(viewRef.get());
                return text.contains("AI service connected")
                        && text.contains("AI screen rice " + suffix)
                        && text.contains("Suggested quantity: 3")
                        && text.contains("Confidence: low");
            }));
        } finally {
            runOnFxThread(() -> {
                viewRef.get().close();
                stageRef.get().close();
            });
        }
    }

    private static String visibleText(Node node) {
        StringBuilder result = new StringBuilder();
        collectText(node, result);
        return result.toString();
    }

    private static void collectText(Node node, StringBuilder result) {
        if (node instanceof Labeled labeled && labeled.getText() != null) {
            result.append(labeled.getText()).append(" | ");
        }
        if (node instanceof Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) collectText(child, result);
        }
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
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(100);
        }
        assertTrue(condition.getAsBoolean(), "Timed out waiting for live JavaFX AI insights.");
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
        if (failure.get() instanceof Exception exception) throw exception;
        if (failure.get() instanceof Error error) throw error;
        if (failure.get() != null) throw new RuntimeException(failure.get());
    }
}
