package com.smartstock.purchases;

import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.PurchaseStatus;
import java.math.BigDecimal;
import java.time.Instant;

public record PurchaseSummaryResponse(
        Long id,
        String supplierName,
        String invoiceNumber,
        Instant purchasedAt,
        long itemCount,
        BigDecimal totalQuantity,
        BigDecimal totalAmount,
        PaymentStatus paymentStatus,
        PurchaseStatus status) {
}
