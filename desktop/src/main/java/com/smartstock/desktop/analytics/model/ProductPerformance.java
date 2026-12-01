package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ProductPerformance(
        Product product,
        int netUnitsSold,
        int saleDays,
        BigDecimal revenue,
        BigDecimal costOfGoodsSold,
        BigDecimal grossProfit,
        BigDecimal grossMarginPercent,
        BigDecimal averageDailySales,
        LocalDate lastSaleDate,
        long daysSinceLastSale) {
}
