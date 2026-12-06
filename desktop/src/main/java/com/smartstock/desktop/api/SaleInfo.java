package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleInfo(Long id, Instant soldAt, BigDecimal subtotal, BigDecimal discountAmount,
        BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount, String paymentMethod, List<Item> items) {
    public record Item(Long productId, String productName, int lineNumber, BigDecimal quantity,
            String unit, BigDecimal unitPrice, BigDecimal lineTotal) {}
}
