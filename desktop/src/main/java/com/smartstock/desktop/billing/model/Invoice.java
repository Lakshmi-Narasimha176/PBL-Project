package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

public record Invoice(
        String invoiceNumber,
        LocalDateTime createdAt,
        List<InvoiceItem> items,
        BigDecimal subtotal,
        BigDecimal discount,
        BigDecimal taxableAmount,
        BigDecimal tax,
        BigDecimal grandTotal,
        PaymentMethod paymentMethod,
        BigDecimal amountReceived,
        BigDecimal changeDue) {

    public Invoice {
        if (invoiceNumber == null || invoiceNumber.isBlank()) {
            throw new IllegalArgumentException("Invoice number is required.");
        }
        Objects.requireNonNull(createdAt, "Invoice date is required.");
        items = List.copyOf(items);
        if (items.isEmpty()) {
            throw new IllegalArgumentException("An invoice must contain at least one item.");
        }
        Objects.requireNonNull(paymentMethod, "Payment method is required.");
    }

    public BigDecimal roundingAdjustment() {
        return grandTotal.subtract(taxableAmount.add(tax)).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
