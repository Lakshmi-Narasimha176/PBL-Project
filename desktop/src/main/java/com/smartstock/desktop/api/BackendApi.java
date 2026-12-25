package com.smartstock.desktop.api;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public interface BackendApi {
    CompletableFuture<HealthStatus> checkHealth();

    CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request);

    CompletableFuture<ShopProfile> login(LoginRequest request);

    CompletableFuture<ShopProfile> currentUser();

    default CompletableFuture<DashboardInfo> dashboard(int days) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Dashboard API is unavailable."));
    }

    CompletableFuture<List<ProductInfo>> listProducts(String search);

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

    default CompletableFuture<PurchasePage> listPurchases(String search, String status, String paymentStatus,
            int page, int size, String sort) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }
    default CompletableFuture<PurchaseInfo> getPurchase(Long purchaseId) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }
    default CompletableFuture<PurchaseInfo> createPurchase(PurchaseRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
    }
    default CompletableFuture<PurchaseInfo> updatePurchase(Long purchaseId, PurchaseRequest request) {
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
    default CompletableFuture<PurchaseInfo> updatePurchasePayment(Long purchaseId, UpdatePurchasePaymentRequest request) {
        return CompletableFuture.failedFuture(new UnsupportedOperationException("Purchases API is unavailable."));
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

    default void setUnauthorizedHandler(Runnable handler) { }

    void logout();
}
