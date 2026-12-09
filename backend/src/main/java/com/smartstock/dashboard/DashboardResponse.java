package com.smartstock.dashboard;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record DashboardResponse(
        InventoryOverview inventory,
        SalesOverview sales,
        PurchaseOverview purchases,
        List<LowStockItem> lowStock,
        List<RecentTransaction> recentTransactions,
        List<Alert> alerts,
        BusinessSummary summary,
        List<DailyMetric> salesTrend,
        List<DailyMetric> purchaseTrend,
        List<TopProduct> topSellingProducts,
        List<CategoryStock> inventoryByCategory) {

    public record InventoryOverview(
            long totalProducts,
            BigDecimal totalAvailableStock,
            BigDecimal purchaseCostInventoryValue,
            BigDecimal sellingPricePotentialValue,
            long lowStockProducts,
            long outOfStockProducts,
            long productsWithoutPurchaseCost,
            List<UnitStock> stockByUnit) {
    }

    public record SalesOverview(
            BigDecimal todaySales,
            long todayTransactions,
            BigDecimal monthlySales,
            BigDecimal averageTransactionValue,
            BigDecimal previousMonthSales) {
    }

    public record PurchaseOverview(
            BigDecimal todayAmount,
            BigDecimal monthlyAmount,
            BigDecimal totalAmount,
            long invoiceCount,
            long pendingReceipts,
            long unpaidInvoices,
            List<RecentPurchase> recentlyReceived) {
    }

    public record RecentPurchase(Long id, String supplierName, BigDecimal amount, Instant purchasedAt, String status) {
    }

    public record LowStockItem(
            Long productId,
            String name,
            String sku,
            BigDecimal availableQuantity,
            BigDecimal threshold,
            boolean outOfStock,
            BigDecimal suggestedReplenishment) {
    }

    public record RecentTransaction(
            Long id,
            String type,
            Instant occurredAt,
            String itemSummary,
            BigDecimal quantity,
            BigDecimal amount,
            String status) {
    }

    public record Alert(String id, String severity, String title, String detail, String action, String target) {
    }

    public record BusinessSummary(
            String salesInsight,
            String inventoryInsight,
            String purchaseInsight,
            String bestSellerInsight) {
    }

    public record DailyMetric(LocalDate date, BigDecimal amount, long transactions) {
    }

    public record TopProduct(Long productId, String name, String sku, BigDecimal quantitySold, BigDecimal salesAmount) {
    }

    public record UnitStock(String unit, BigDecimal quantity) {
    }

    public record CategoryStock(String category, long productCount) {
    }
}
