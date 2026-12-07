package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record DashboardInfo(
        Inventory inventory, Sales sales, Purchases purchases, List<LowStockItem> lowStock,
        List<RecentTransaction> recentTransactions, List<Alert> alerts, BusinessSummary summary,
        List<DailyMetric> salesTrend, List<DailyMetric> purchaseTrend,
        List<TopProduct> topSellingProducts, List<CategoryStock> inventoryByCategory) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Inventory(long totalProducts, BigDecimal totalAvailableStock,
            BigDecimal purchaseCostInventoryValue, BigDecimal sellingPricePotentialValue,
            long lowStockProducts, long outOfStockProducts, long productsWithoutPurchaseCost,
            List<UnitStock> stockByUnit) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Sales(BigDecimal todaySales, long todayTransactions, BigDecimal monthlySales,
            BigDecimal averageTransactionValue, BigDecimal previousMonthSales) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Purchases(BigDecimal todayAmount, BigDecimal monthlyAmount, BigDecimal totalAmount,
            long invoiceCount, long pendingReceipts, long unpaidInvoices, List<RecentPurchase> recentlyReceived) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecentPurchase(Long id, String supplierName, BigDecimal amount, Instant purchasedAt, String status) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record LowStockItem(Long productId, String name, String sku, BigDecimal availableQuantity,
            BigDecimal threshold, boolean outOfStock, BigDecimal suggestedReplenishment) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RecentTransaction(Long id, String type, Instant occurredAt, String itemSummary,
            BigDecimal quantity, BigDecimal amount, String status) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Alert(String id, String severity, String title, String detail, String action, String target) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BusinessSummary(String salesInsight, String inventoryInsight,
            String purchaseInsight, String bestSellerInsight) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record DailyMetric(LocalDate date, BigDecimal amount, long transactions) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TopProduct(Long productId, String name, String sku, BigDecimal quantitySold,
            BigDecimal salesAmount) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnitStock(String unit, BigDecimal quantity) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CategoryStock(String category, long productCount) {}
}
