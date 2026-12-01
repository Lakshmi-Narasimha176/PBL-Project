package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record MovementClassification(
        Product product,
        int unitsSold,
        int saleDays,
        BigDecimal currentStock,
        BigDecimal averageDailySales,
        LocalDate lastSaleDate,
        long daysSinceLastSale) {
}
