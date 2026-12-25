package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleResponse(
        Long id,
        Instant soldAt,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxRate,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        String paymentMethod,
        List<SaleItemResponse> items) {
    public SaleResponse {
        items = items == null ? null : List.copyOf(items);
    }
}
