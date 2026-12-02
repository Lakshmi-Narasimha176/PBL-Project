package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record SaleItemResponse(
        Long productId,
        String productName,
        int lineNumber,
        BigDecimal quantity,
        String unit,
        BigDecimal unitPrice,
        BigDecimal lineTotal) {
}
