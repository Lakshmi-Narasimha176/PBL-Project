package com.smartstock.products;

import java.math.BigDecimal;

public record ProductResponse(
        Long id,
        String name,
        String sku,
        String category,
        String marketCommodity,
        String unit,
        BigDecimal purchasePrice,
        BigDecimal sellingPrice,
        BigDecimal lowStockThreshold,
        boolean active,
        BigDecimal currentStock,
        boolean lowStock) {
}
