package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record SaleItemResponse(
        Long saleItemId,
        Long productId,
        String productName,
        int lineNumber,
        BigDecimal quantity,
        String unit,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
    public SaleItemResponse(Long productId, String productName, int lineNumber, BigDecimal quantity,
            String unit, BigDecimal unitPrice, BigDecimal lineTotal) {
        this(null, productId, productName, lineNumber, quantity, unit, unitPrice, lineTotal);
    }
}
