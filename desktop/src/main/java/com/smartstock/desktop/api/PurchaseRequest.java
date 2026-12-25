package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseRequest(
        Long supplierId,
        Instant purchasedAt,
        String invoiceNumber,
        LocalDate invoiceDate,
        String paymentStatus,
        String paymentMethod,
        String notes,
        BigDecimal additionalCharges,
        List<Item> items) {

    public record Item(
            Long productId,
            BigDecimal quantity,
            BigDecimal unitCost,
            BigDecimal discountAmount,
            BigDecimal taxRate) {
    }
}
