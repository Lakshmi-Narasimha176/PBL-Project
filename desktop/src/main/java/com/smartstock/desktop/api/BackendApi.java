package com.smartstock.desktop.api;

import java.util.Optional;
import java.util.List;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.time.Instant;

public interface BackendApi {
    /** Authenticated call under /api/v1/purchases; suffix is a path and query, body may be null. */
    default CompletableFuture<com.fasterxml.jackson.databind.JsonNode> purchases(String method, String suffix, Object body) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases are not available."));
    }

    default CompletableFuture<com.fasterxml.jackson.databind.JsonNode> uploadPurchaseInvoice(
            Long purchaseId, java.nio.file.Path file) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Invoice upload is unavailable."));
    }

    default CompletableFuture<com.fasterxml.jackson.databind.JsonNode> festivalEvents(String method, String suffix, Object body) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Festival events are unavailable."));
    }

    default CompletableFuture<com.fasterxml.jackson.databind.JsonNode> marketPrices(String method, String suffix, Object body) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Market prices are unavailable."));
    }

    default CompletableFuture<ProductInfo> mapProductMarketCommodity(Long productId, String commodity) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Product market mapping is unavailable."));
    }

    CompletableFuture<HealthStatus> checkHealth();

    CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request);

    CompletableFuture<ShopProfile> login(LoginRequest request);

    CompletableFuture<ShopProfile> currentUser();

    default CompletableFuture<ShopSettingsProfile> shopProfile() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Shop profile API is unavailable."));
    }

    default CompletableFuture<ShopSettingsProfile> updateShopProfile(UpdateShopProfileRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Shop profile API is unavailable."));
    }

    default CompletableFuture<DashboardInfo> dashboard(int days) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Dashboard API is unavailable."));
    }

    CompletableFuture<List<ProductInfo>> listProducts(String search);

    CompletableFuture<SaleResponse> createSale(CreateSaleRequest request);

    CompletableFuture<SalesPageResponse> listSales(int page, int size, Instant from, Instant to);

    CompletableFuture<SaleResponse> getSale(Long saleId);

    default CompletableFuture<List<SaleReturnInfo>> listSaleReturns(Long saleId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }
    default CompletableFuture<SaleReturnInfo> requestSaleReturn(Long saleId, SaleReturnRequest request, String idempotencyKey) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }
    default CompletableFuture<SaleReturnInfo> approveSaleReturn(Long returnId, SaleReturnApproval request, String idempotencyKey) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }
    default CompletableFuture<SaleReturnInfo> rejectSaleReturn(Long returnId, String reason) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }
    default CompletableFuture<SaleReturnInfo.Refund> settleSaleRefund(Long refundId, String reference, String idempotencyKey) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }
    default CompletableFuture<SaleReturnInfo.Refund> failSaleRefund(Long refundId, String reason) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Returns API is unavailable."));
    }

    CompletableFuture<SalesSummaryResponse> getSalesSummary(Instant from, Instant to);

    CompletableFuture<ProductInfo> getProduct(Long productId);

    CompletableFuture<ProductInfo> createProduct(CreateProductRequest request);

    CompletableFuture<ProductInfo> updateProduct(Long productId, UpdateProductRequest request);

    CompletableFuture<ProductInfo> deactivateProduct(Long productId);

    default CompletableFuture<List<SupplierInfo>> listSuppliers() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<SupplierInfo> getSupplier(Long supplierId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<SupplierInfo> createSupplier(SupplierRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<SupplierInfo> updateSupplier(Long supplierId, SupplierRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<SupplierInfo> setSupplierActive(Long supplierId, boolean active) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<SupplierPurchasePage> supplierPurchaseHistory(Long supplierId, int page, int size) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Suppliers API is unavailable."));
    }
    default CompletableFuture<List<SupplierQuoteInfo>> supplierQuotes(Long productId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Supplier quotes API is unavailable."));
    }
    default CompletableFuture<SupplierQuoteInfo> createSupplierQuote(SupplierQuoteRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Supplier quotes API is unavailable."));
    }
    default CompletableFuture<NotificationPage> listNotifications(int page, int size, String type,
            String severity, Boolean read, Boolean resolved, String search) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<NotificationInfo> getNotification(Long notificationId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<NotificationSummary> notificationSummary() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<NotificationInfo> markNotificationRead(Long notificationId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<Integer> markAllNotificationsRead() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<NotificationInfo> resolveNotification(Long notificationId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }
    default CompletableFuture<Integer> resolveAllNotifications() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Notifications API is unavailable."));
    }

    default CompletableFuture<SaleInfo> createSale(SaleRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Sales API is unavailable."));
    }

    default CompletableFuture<SalesPage> listSales(int page, int size) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Sales API is unavailable."));
    }

    default CompletableFuture<ReportsInfo> reports(Instant from, Instant to) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Reports API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> createPurchase(PurchaseRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchasePage> listPurchases(int page, int size, String search,
            String status, String paymentStatus, Instant from, Instant to, String sort) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> getPurchase(Long purchaseId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> updatePurchaseDraft(Long purchaseId, PurchaseRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> orderPurchase(Long purchaseId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> receivePurchase(Long purchaseId, ReceivePurchaseRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> cancelPurchase(Long purchaseId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    default CompletableFuture<PurchaseInfo> updatePurchasePayment(Long purchaseId,
            UpdatePurchasePaymentRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }

    CompletableFuture<List<StockMovementInfo>> listStockMovements(Long productId);

    CompletableFuture<StockMovementInfo> adjustStock(Long productId, StockAdjustmentRequest request);

    CompletableFuture<AiDtos.StatusResponse> aiStatus();

    CompletableFuture<AiDtos.InventoryInsightsResponse> aiInventoryInsights();

    CompletableFuture<AiDtos.DemandForecastResponse> aiDemandForecast(AiDtos.DemandForecastRequest request);

    CompletableFuture<AiDtos.ProcurementRecommendationsResponse> aiProcurementRecommendations(
            AiDtos.ProcurementRecommendationsRequest request);

    Optional<ShopProfile> currentProfile();

    default CompletableFuture<ShopProfileResponse> getShopProfile() {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Profile API is unavailable."));
    }

    default CompletableFuture<ShopProfileResponse> updateShopProfile(UpdateProfileRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Profile API is unavailable."));
    }

    default void setUnauthorizedHandler(Runnable handler) { }

    void logout();
}
