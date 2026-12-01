package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record CreateProductRequest(
        String name,
        String sku,
        String category,
        String unit,
        BigDecimal purchasePrice,
        BigDecimal sellingPrice,
        BigDecimal lowStockThreshold,
        BigDecimal openingStock) {
}
