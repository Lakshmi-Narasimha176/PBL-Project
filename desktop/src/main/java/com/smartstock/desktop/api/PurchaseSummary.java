package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;

public record PurchaseSummary(
        Long id,
        String supplierName,
        String invoiceNumber,
        Instant purchasedAt,
        long itemCount,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        String paymentStatus,
        String status) {
}
