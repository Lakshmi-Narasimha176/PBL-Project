package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record ProductInfo(
        Long id,
        String name,
        String sku,
        String category,
        String unit,
        BigDecimal purchasePrice,
        BigDecimal sellingPrice,
        BigDecimal lowStockThreshold,
        boolean active,
        BigDecimal currentStock,
        boolean lowStock,
        String marketCommodity) {

    public ProductInfo(Long id, String name, String sku, String category, String unit, BigDecimal purchasePrice,
            BigDecimal sellingPrice, BigDecimal lowStockThreshold, boolean active, BigDecimal currentStock,
            boolean lowStock) {
        this(id, name, sku, category, unit, purchasePrice, sellingPrice, lowStockThreshold, active, currentStock,
                lowStock, null);
    }
}
