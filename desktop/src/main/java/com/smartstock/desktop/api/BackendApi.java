package com.smartstock.desktop.api;

import java.util.Optional;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.time.Instant;

public interface BackendApi {
    CompletableFuture<HealthStatus> checkHealth();

    CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request);

    CompletableFuture<ShopProfile> login(LoginRequest request);

    CompletableFuture<ShopProfile> currentUser();

    CompletableFuture<List<ProductInfo>> listProducts(String search);

    CompletableFuture<ProductInfo> getProduct(Long productId);

    CompletableFuture<ProductInfo> createProduct(CreateProductRequest request);

    CompletableFuture<ProductInfo> updateProduct(Long productId, UpdateProductRequest request);

    CompletableFuture<ProductInfo> deactivateProduct(Long productId);

    default CompletableFuture<SaleInfo> createSale(SaleRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Sales API is unavailable."));
    }

    default CompletableFuture<SalesPage> listSales(int page, int size) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Sales API is unavailable."));
    }

    default CompletableFuture<ReportsInfo> reports(Instant from, Instant to) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Reports API is unavailable."));
    }

    CompletableFuture<List<StockMovementInfo>> listStockMovements(Long productId);

    CompletableFuture<StockMovementInfo> adjustStock(Long productId, StockAdjustmentRequest request);

    CompletableFuture<AiDtos.StatusResponse> aiStatus();

    CompletableFuture<AiDtos.InventoryInsightsResponse> aiInventoryInsights();

    CompletableFuture<AiDtos.DemandForecastResponse> aiDemandForecast(AiDtos.DemandForecastRequest request);

    CompletableFuture<AiDtos.ProcurementRecommendationsResponse> aiProcurementRecommendations(
            AiDtos.ProcurementRecommendationsRequest request);

    Optional<ShopProfile> currentProfile();

    void logout();
}
