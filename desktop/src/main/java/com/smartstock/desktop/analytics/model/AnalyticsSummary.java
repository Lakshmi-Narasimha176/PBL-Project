package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record AnalyticsSummary(
        BigDecimal sales,
        BigDecimal purchases,
        BigDecimal grossProfit,
        BigDecimal grossMarginPercent,
        BigDecimal totalStock,
        BigDecimal inventoryCostValue,
        BigDecimal inventorySellingValue,
        BigDecimal potentialInventoryProfit,
        long lowStockProducts,
        Map<String, BigDecimal> categoryInventoryCost,
        List<DailyTrend> dailyTrends,
        BigDecimal previousSales,
        BigDecimal previousPurchases,
        BigDecimal previousGrossProfit) {

    public AnalyticsSummary {
        categoryInventoryCost = Map.copyOf(categoryInventoryCost);
        dailyTrends = List.copyOf(dailyTrends);
    }
}
