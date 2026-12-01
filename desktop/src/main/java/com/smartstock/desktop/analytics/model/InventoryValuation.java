package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.util.Map;

public record InventoryValuation(
        BigDecimal totalStock,
        BigDecimal inventoryCostValue,
        BigDecimal inventorySellingValue,
        BigDecimal potentialGrossProfit,
        Map<String, BigDecimal> categoryCostValue) {

    public InventoryValuation {
        categoryCostValue = Map.copyOf(categoryCostValue);
    }
}
