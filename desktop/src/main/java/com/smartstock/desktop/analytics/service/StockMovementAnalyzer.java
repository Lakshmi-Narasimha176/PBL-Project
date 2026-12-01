package com.smartstock.desktop.analytics.service;

import com.smartstock.desktop.analytics.data.MockDataset;
import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.model.MovementClassification;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.ProductPerformance;

import java.math.BigDecimal;
import java.util.List;

public final class StockMovementAnalyzer {
    public static final BigDecimal FAST_MOVEMENT_UNITS_PER_DAY = new BigDecimal("0.40");
    public static final BigDecimal SLOW_MOVEMENT_UNITS_PER_DAY = new BigDecimal("0.10");
    public static final long SLOW_LAST_SALE_DAYS = 21;

    private final SalesAnalyticsService analyticsService = new SalesAnalyticsService();

    public List<MovementClassification> fastMoving(
            MockDataset data, DateRange range, String category, String search) {
        return classify(data, range, category, search).stream()
                .filter(product -> product.averageDailySales().compareTo(FAST_MOVEMENT_UNITS_PER_DAY) >= 0)
                .sorted(java.util.Comparator.comparing(MovementClassification::averageDailySales).reversed())
                .toList();
    }

    public List<MovementClassification> slowMoving(
            MockDataset data, DateRange range, String category, String search) {
        return classify(data, range, category, search).stream()
                .filter(product -> product.averageDailySales().compareTo(SLOW_MOVEMENT_UNITS_PER_DAY) < 0
                        && (product.lastSaleDate() == null
                        || product.daysSinceLastSale() >= SLOW_LAST_SALE_DAYS))
                .sorted(java.util.Comparator.comparingLong(MovementClassification::daysSinceLastSale).reversed())
                .toList();
    }

    private List<MovementClassification> classify(
            MockDataset data, DateRange range, String category, String search) {
        List<ProductPerformance> performance = analyticsService.productPerformance(data, range, category, search);
        return performance.stream()
                .map(item -> new MovementClassification(
                        item.product(),
                        item.netUnitsSold(),
                        item.saleDays(),
                        item.product().availableQuantity(),
                        item.averageDailySales(),
                        item.lastSaleDate(),
                        item.lastSaleDate() == null
                                ? range.numberOfDays()
                                : item.daysSinceLastSale()))
                .toList();
    }
}
