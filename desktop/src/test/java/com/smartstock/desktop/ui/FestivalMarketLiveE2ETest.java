package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ListView;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

/** Live UI/API workflow against an isolated backend and database. */
class FestivalMarketLiveE2ETest {
    private static final String PASSWORD = "TestOnly!Pass1234";

    @BeforeAll
    static void initializeJavaFx() throws Exception {
        CountDownLatch startup = new CountDownLatch(1);
        try {
            Platform.startup(() -> { Platform.setImplicitExit(false); startup.countDown(); });
        } catch (IllegalStateException alreadyStarted) {
            Platform.setImplicitExit(false); startup.countDown();
        }
        assertTrue(startup.await(10, TimeUnit.SECONDS));
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "SMARTSTOCK_LIVE_E2E", matches = "true")
    void savesMarketPriceAndLoadsFestivalAnalysisThroughJavaFx() throws Exception {
        String apiUrl = System.getenv().getOrDefault("SMARTSTOCK_API_URL", "http://127.0.0.1:8080");
        BackendApiClient api = new BackendApiClient(HttpClient.newHttpClient(), new ApplicationConfig(URI.create(apiUrl)));
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        ShopProfile shop = api.register(new OwnerRegistrationRequest("Festival market UI " + suffix,
                "Isolated JavaFX workflow", "Synthetic owner", "festival-market-" + suffix + "@example.test",
                PASSWORD, PASSWORD)).get(20, TimeUnit.SECONDS);
        var product = api.createProduct(new CreateProductRequest("UI tomato " + suffix, "UI-TOMATO-" + suffix,
                "Produce", "kg", new BigDecimal("12.00"), new BigDecimal("20.00"),
                new BigDecimal("1.0000"), new BigDecimal("0.0000"))).get(20, TimeUnit.SECONDS);
        LocalDate eventDate = LocalDate.now().plusDays(3);
        JsonNode event = api.festivalEvents("POST", "", Map.of("eventName", "UI test festival " + suffix, "state", "Karnataka",
                "city", "Bengaluru", "startDate", eventDate.toString(), "endDate", eventDate.toString(),
                "productIds", List.of(product.id()))).get(20, TimeUnit.SECONDS);

        AtomicReference<FestivalMarketIntelligenceView> viewRef = new AtomicReference<>();
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        runOnFxThread(() -> {
            FestivalMarketIntelligenceView view = new FestivalMarketIntelligenceView(api, true);
            viewRef.set(view);
            Stage stage = new Stage(); stage.setScene(new Scene(view, 1480, 980)); stage.show(); stageRef.set(stage);
        });
        try {
            await(() -> onFxValue(() -> label(viewRef.get(), "#market-status").getText().startsWith("Shop locality:")));
            runOnFxThread(() -> {
                field(viewRef.get(), "#market-commodity").setText("Tomato");
                field(viewRef.get(), "#market-area").setText("Bengaluru");
                field(viewRef.get(), "#market-name").setText("JavaFX test mandi");
                field(viewRef.get(), "#market-price").setText("32.50");
                button(viewRef.get(), "#market-save-price").fire();
            });
            await(() -> onFxValue(() -> label(viewRef.get(), "#market-status").getText().contains("dated observation(s) loaded")));
            assertTrue(onFxValue(() -> ((TableView<?>) viewRef.get().lookup("#market-price-history")).getItems().size() == 1),
                    "JavaFX market history should display the backend-persisted observation.");
            await(() -> onFxValue(() -> ((ListView<JsonNode>) viewRef.get().lookup("#festival-event-list")).getItems().size() == 1));
            runOnFxThread(() -> {
                ListView<JsonNode> events = (ListView<JsonNode>) viewRef.get().lookup("#festival-event-list");
                events.getSelectionModel().selectFirst();
                button(viewRef.get(), "#festival-analyze").fire();
            });
            await(() -> onFxValue(() -> textArea(viewRef.get(), "#festival-analysis").getText()
                    .contains("comparable occurrences: 0")));
            assertTrue(onFxValue(() -> label(viewRef.get(), "#festival-status").getText().contains("Historical comparison loaded")));

            BackendApiClient otherApi = new BackendApiClient(HttpClient.newHttpClient(),
                    new ApplicationConfig(URI.create(apiUrl)));
            otherApi.register(new OwnerRegistrationRequest("Other festival market " + suffix,
                    "Separate isolated locality", "Synthetic other owner", "other-festival-market-" + suffix + "@example.test",
                    PASSWORD, PASSWORD)).get(20, TimeUnit.SECONDS);
            JsonNode otherEvents = otherApi.festivalEvents("GET", "", null).get(20, TimeUnit.SECONDS);
            JsonNode otherPrices = otherApi.marketPrices("GET", "?commodity=Tomato&marketArea=Bengaluru", null)
                    .get(20, TimeUnit.SECONDS);
            assertTrue(otherEvents.isArray() && otherEvents.isEmpty(), "Festival events must stay scoped to their owner shop.");
            assertTrue(otherPrices.isArray() && otherPrices.isEmpty(), "Market observations must stay scoped to their owner shop.");
            try {
                otherApi.festivalEvents("GET", "/" + event.path("id").asLong() + "/analysis", null)
                        .get(20, TimeUnit.SECONDS);
                throw new AssertionError("Another shop must not load festival analysis for a foreign event.");
            } catch (java.util.concurrent.ExecutionException expected) {
                Throwable cause = expected.getCause();
                while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
                    cause = cause.getCause();
                }
                assertTrue(cause instanceof com.smartstock.desktop.api.ApiException apiError
                                && apiError.statusCode() == 404,
                        "Foreign festival analysis should be hidden as not found.");
            }
        } finally {
            runOnFxThread(() -> stageRef.get().close());
        }
    }

    private static TextField field(Node root, String selector) { return (TextField) root.lookup(selector); }
    private static Button button(Node root, String selector) { return (Button) root.lookup(selector); }
    private static javafx.scene.control.Label label(Node root, String selector) {
        return (javafx.scene.control.Label) root.lookup(selector);
    }
    private static TextArea textArea(Node root, String selector) { return (TextArea) root.lookup(selector); }

    private static boolean onFxValue(BooleanSupplier condition) throws Exception {
        AtomicReference<Boolean> result = new AtomicReference<>(false);
        runOnFxThread(() -> result.set(condition.getAsBoolean()));
        return result.get();
    }
    private static void await(CheckedBooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < until) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(100);
        }
        assertTrue(condition.getAsBoolean(), "Timed out waiting for JavaFX festival/market live workflow.");
    }
    private static void runOnFxThread(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> { try { action.run(); } catch (Throwable error) { failure.set(error); }
            finally { done.countDown(); } });
        assertTrue(done.await(20, TimeUnit.SECONDS));
        if (failure.get() instanceof Exception error) throw error;
        if (failure.get() instanceof Error error) throw error;
        if (failure.get() != null) throw new RuntimeException(failure.get());
    }

    @FunctionalInterface
    private interface CheckedBooleanSupplier { boolean getAsBoolean() throws Exception; }
}
