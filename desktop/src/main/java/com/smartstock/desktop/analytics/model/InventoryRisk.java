package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record InventoryRisk(
        Product product,
        String riskType,
        RiskLevel level,
        String detail,
        BigDecimal daysUntilStockout,
        LocalDate expiryDate) {
}
