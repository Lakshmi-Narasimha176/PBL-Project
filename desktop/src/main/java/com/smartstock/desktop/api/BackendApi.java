package com.smartstock.desktop.api;

import java.util.Optional;
import java.util.List;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

public interface BackendApi {
    CompletableFuture<HealthStatus> checkHealth();

    CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request);

    CompletableFuture<ShopProfile> login(LoginRequest request);

    CompletableFuture<ShopProfile> currentUser();

    CompletableFuture<List<ProductInfo>> listProducts(String search);

    CompletableFuture<SaleResponse> createSale(CreateSaleRequest request);

    CompletableFuture<SalesPageResponse> listSales(int page, int size, Instant from, Instant to);

    CompletableFuture<SaleResponse> getSale(Long saleId);

    CompletableFuture<SalesSummaryResponse> getSalesSummary(Instant from, Instant to);

    CompletableFuture<ProductInfo> getProduct(Long productId);

    CompletableFuture<ProductInfo> createProduct(CreateProductRequest request);

    CompletableFuture<ProductInfo> updateProduct(Long productId, UpdateProductRequest request);

    CompletableFuture<ProductInfo> deactivateProduct(Long productId);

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
