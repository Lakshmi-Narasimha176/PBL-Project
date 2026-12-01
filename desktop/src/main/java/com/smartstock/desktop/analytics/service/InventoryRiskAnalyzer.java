package com.smartstock.desktop.analytics.service;

import com.smartstock.desktop.analytics.data.MockDataset;
import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.model.InventoryRisk;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.ProductPerformance;
import com.smartstock.desktop.analytics.model.RiskLevel;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class InventoryRiskAnalyzer {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final BigDecimal NINETY_DAYS = BigDecimal.valueOf(90);
    private final SalesAnalyticsService analyticsService = new SalesAnalyticsService();

    public List<InventoryRisk> analyze(
            MockDataset data, String category, String search) {
        List<ProductPerformance> performance = analyticsService.productPerformance(
                data,
                DateRange.DAYS_90,
                category,
                search);
        List<InventoryRisk> risks = new ArrayList<>();
        for (ProductPerformance item : performance) {
            Product product = item.product();
            BigDecimal stock = product.availableQuantity();
            BigDecimal dailySales = item.averageDailySales();
            if (stock.compareTo(product.minimumStock()) < 0) {
                RiskLevel level = stock.signum() == 0
                        ? RiskLevel.CRITICAL
                        : stock.compareTo(product.safetyStock()) <= 0 ? RiskLevel.HIGH : RiskLevel.MEDIUM;
                risks.add(risk(product, "Low stock", level,
                        stock.stripTrailingZeros().toPlainString() + " in stock; minimum "
                                + product.minimumStock().stripTrailingZeros().toPlainString(),
                        null, null));
            }
            if (dailySales.signum() > 0) {
                BigDecimal stockoutDays = stock.divide(dailySales, 1, RoundingMode.HALF_UP);
                BigDecimal daysUntilSafetyStock = stock.subtract(product.safetyStock())
                        .max(ZERO)
                        .divide(dailySales, 1, RoundingMode.HALF_UP);
                boolean reorderBeforeLead = daysUntilSafetyStock.compareTo(
                        BigDecimal.valueOf(product.supplierLeadDays())) <= 0;
                BigDecimal highRiskThreshold = BigDecimal.valueOf(product.supplierLeadDays())
                        .add(BigDecimal.valueOf(7));
                if (stockoutDays.compareTo(highRiskThreshold) <= 0 || reorderBeforeLead) {
                    RiskLevel level = stockoutDays.compareTo(BigDecimal.valueOf(product.supplierLeadDays())) <= 0
                            ? RiskLevel.CRITICAL
                            : reorderBeforeLead ? RiskLevel.HIGH : RiskLevel.MEDIUM;
                    risks.add(risk(product, "Stockout", level,
                            "Estimated stockout in " + stockoutDays.toPlainString()
                                    + " days; safety-stock reorder point in "
                                    + daysUntilSafetyStock.toPlainString() + " days; supplier lead "
                                    + product.supplierLeadDays() + " days",
                            stockoutDays, null));
                }
                BigDecimal stockCover = stock.divide(dailySales, 1, RoundingMode.HALF_UP);
                BigDecimal ninetyDayDemand = dailySales.multiply(NINETY_DAYS);
                if (stockCover.compareTo(NINETY_DAYS) > 0
                        && stock.compareTo(product.minimumStock().multiply(BigDecimal.valueOf(2))) > 0) {
                    RiskLevel level = stockCover.compareTo(BigDecimal.valueOf(180)) > 0
                            ? RiskLevel.HIGH
                            : RiskLevel.MEDIUM;
                    risks.add(risk(product, "Overstock",
                            level,
                            stockCover.toPlainString() + " estimated days on hand"
                                    + " (90-day demand " + ninetyDayDemand.stripTrailingZeros().toPlainString() + ")",
                            stockCover, null));
                }
            }
            if (dailySales.compareTo(StockMovementAnalyzer.SLOW_MOVEMENT_UNITS_PER_DAY) < 0
                    && item.daysSinceLastSale() >= StockMovementAnalyzer.SLOW_LAST_SALE_DAYS) {
                RiskLevel level = item.daysSinceLastSale() >= 60 ? RiskLevel.HIGH : RiskLevel.MEDIUM;
                risks.add(risk(product, "Slow moving", level,
                        "Average " + dailySales.setScale(2, RoundingMode.HALF_UP).toPlainString()
                                + " units/day; last sale " + item.daysSinceLastSale() + " days ago",
                        null, null));
            }
            if (product.expiryDate() != null
                    && !product.expiryDate().isBefore(data.asOfDate())
                    && !product.expiryDate().isAfter(data.asOfDate().plusDays(30))) {
                long daysToExpiry = ChronoUnit.DAYS.between(data.asOfDate(), product.expiryDate());
                RiskLevel level = daysToExpiry <= 7
                        ? RiskLevel.CRITICAL
                        : daysToExpiry <= 14 ? RiskLevel.HIGH : RiskLevel.MEDIUM;
                risks.add(risk(product, "Expiry", level,
                        "Sample expiry date " + product.expiryDate() + " (" + daysToExpiry + " days)",
                        null, product.expiryDate()));
            }
        }
        return risks.stream()
                .sorted(Comparator.comparing(InventoryRisk::level)
                        .thenComparing(InventoryRisk::riskType)
                        .thenComparing(risk -> risk.product().name()))
                .toList();
    }

    private InventoryRisk risk(
            Product product,
            String type,
            RiskLevel level,
            String detail,
            BigDecimal daysUntilStockout,
            java.time.LocalDate expiryDate) {
        return new InventoryRisk(product, type, level, detail, daysUntilStockout, expiryDate);
    }
}
