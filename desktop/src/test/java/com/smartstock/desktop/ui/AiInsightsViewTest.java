package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.desktop.api.AiDtos;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateSaleRequest;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.HealthStatus;
import com.smartstock.desktop.api.LoginRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleResponse;
import com.smartstock.desktop.api.SalesPageResponse;
import com.smartstock.desktop.api.SalesSummaryResponse;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.api.StockAdjustmentRequest;
import com.smartstock.desktop.api.StockMovementInfo;
import com.smartstock.desktop.api.UpdateProductRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class AiInsightsViewTest {
    private AiInsightsView activeView;

    @BeforeAll
    static void initJavaFx() throws Exception {
        CountDownLatch startupLatch = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                startupLatch.countDown();
            });
        } catch (IllegalStateException ignored) {
            Platform.setImplicitExit(false);
            startupLatch.countDown();
        }
        assertTrue(startupLatch.await(5, TimeUnit.SECONDS), "JavaFX toolkit initialization timed out");

        // Warm up JavaFX toolkit, controls, skins, and graphics pipeline so tests run deterministically
        CountDownLatch warmupLatch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                new Label();
                new Button();
                new TextField();
                new ComboBox<>();
                new ScrollPane();
                new ProgressIndicator();
            } finally {
                warmupLatch.countDown();
            }
        });
        assertTrue(warmupLatch.await(5, TimeUnit.SECONDS), "JavaFX warmup timed out");
    }

    @AfterEach
    void tearDown() throws Exception {
        if (activeView != null) {
            runOnFxThread(() -> {
                activeView.close();
                activeView = null;
            });
        }
        drainFxEvents();
    }

    @Test
    void screenInitializesWithoutErrors() throws Exception {
        runOnFxThread(() -> {
            FakeBackendApi fakeApi = new FakeBackendApi();
            activeView = new AiInsightsView(fakeApi);
            assertNotNull(activeView.root());
            assertTrue(activeView.getStyleClass().contains("ai-view"));
        });
    }

    @Test
    void handlesAiServiceFailureGracefully() throws Exception {
        runOnFxThread(() -> {
            FailingBackendApi failingApi = new FailingBackendApi();
            activeView = new AiInsightsView(failingApi);
            assertDoesNotThrow(activeView::start);
        });
    }

    @Test
    void rendersSuccessfulAiInsights() throws Exception {
        runOnFxThread(() -> {
            FakeBackendApi fakeApi = new FakeBackendApi();
            activeView = new AiInsightsView(fakeApi);
            assertDoesNotThrow(activeView::start);
        });
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS), "JavaFX thread action timed out");
        if (failure.get() != null) {
            if (failure.get() instanceof Exception e) {
                throw e;
            } else if (failure.get() instanceof Error err) {
                throw err;
            } else {
                throw new RuntimeException(failure.get());
            }
        }
    }

    private static void drainFxEvents() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(latch::countDown);
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Draining JavaFX events timed out");
    }

    private static class FakeBackendApi implements BackendApi {
        @Override
        public CompletableFuture<HealthStatus> checkHealth() {
            return CompletableFuture.completedFuture(HealthStatus.connected());
        }

        @Override
        public CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ShopProfile> login(LoginRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ShopProfile> currentUser() {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<List<ProductInfo>> listProducts(String search) {
            return CompletableFuture.completedFuture(List.of(
                    new ProductInfo(1L, "Rice", "RICE-1", "Pantry", "kg",
                            BigDecimal.ONE, BigDecimal.TEN, BigDecimal.valueOf(2), true, BigDecimal.valueOf(1.5), true)));
        }

        @Override
        public CompletableFuture<SaleResponse> createSale(CreateSaleRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<SalesPageResponse> listSales(
                int page, int size, java.time.Instant from, java.time.Instant to) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<SaleResponse> getSale(Long saleId) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<SalesSummaryResponse> getSalesSummary(
                java.time.Instant from, java.time.Instant to) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ProductInfo> getProduct(Long productId) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ProductInfo> createProduct(CreateProductRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ProductInfo> updateProduct(Long productId, UpdateProductRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<ProductInfo> deactivateProduct(Long productId) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<List<StockMovementInfo>> listStockMovements(Long productId) {
            return CompletableFuture.completedFuture(Collections.emptyList());
        }

        @Override
        public CompletableFuture<StockMovementInfo> adjustStock(Long productId, StockAdjustmentRequest request) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<AiDtos.StatusResponse> aiStatus() {
            return CompletableFuture.completedFuture(
                    new AiDtos.StatusResponse("ok", List.of("inventory-insights", "demand-forecast")));
        }

        @Override
        public CompletableFuture<AiDtos.InventoryInsightsResponse> aiInventoryInsights() {
            return CompletableFuture.completedFuture(
                    new AiDtos.InventoryInsightsResponse(
                            "2026-11-26T12:00:00Z", 1, 1, 0,
                            List.of(new AiDtos.InventoryRisk(
                                    1L, "Rice", "RICE-1", "kg",
                                    BigDecimal.valueOf(1.5), BigDecimal.valueOf(2.0),
                                    "approaching_threshold", null,
                                    "Stock is low", "high", "sufficient"))));
        }

        @Override
        public CompletableFuture<AiDtos.DemandForecastResponse> aiDemandForecast(AiDtos.DemandForecastRequest request) {
            return CompletableFuture.completedFuture(
                    new AiDtos.DemandForecastResponse(
                            1L, 30, BigDecimal.valueOf(50.0),
                            "none", "medium", "sufficient", "linear_regression_time_trend",
                            "unvalidated_predictive_accuracy", "Trend observed"));
        }

        @Override
        public CompletableFuture<AiDtos.ProcurementRecommendationsResponse> aiProcurementRecommendations(
                AiDtos.ProcurementRecommendationsRequest request) {
            return CompletableFuture.completedFuture(
                    new AiDtos.ProcurementRecommendationsResponse(
                            "2026-11-26T12:00:00Z",
                            List.of(new AiDtos.ProcurementRecommendation(
                                    1L, "replenish", BigDecimal.valueOf(1.5),
                                    BigDecimal.valueOf(50.0), BigDecimal.valueOf(48.5),
                                    "Lead time replenishment", "medium", "sufficient", "lead_time_rule"))));
        }

        @Override
        public Optional<ShopProfile> currentProfile() {
            return Optional.empty();
        }

        @Override
        public void logout() {
        }
    }

    private static class FailingBackendApi extends FakeBackendApi {
        @Override
        public CompletableFuture<AiDtos.StatusResponse> aiStatus() {
            return CompletableFuture.failedFuture(new RuntimeException("Connection refused"));
        }

        @Override
        public CompletableFuture<AiDtos.InventoryInsightsResponse> aiInventoryInsights() {
            return CompletableFuture.failedFuture(new RuntimeException("Connection refused"));
        }

        @Override
        public CompletableFuture<List<ProductInfo>> listProducts(String search) {
            return CompletableFuture.failedFuture(new RuntimeException("Connection refused"));
        }
    }
}
