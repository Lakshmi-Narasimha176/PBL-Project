package com.smartstock.desktop.api;

import java.math.BigDecimal;

public record SalesSummaryResponse(
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        long saleCount) {
}
