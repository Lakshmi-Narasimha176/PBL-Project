package com.smartstock.desktop.supplier.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record PurchaseRecord(
        String reference,
        LocalDate purchaseDate,
        String products,
        int quantity,
        BigDecimal amount,
        PaymentStatus paymentStatus,
        BigDecimal outstandingAmount) {

    public PurchaseRecord {
        Objects.requireNonNull(reference);
        Objects.requireNonNull(purchaseDate);
        Objects.requireNonNull(products);
        Objects.requireNonNull(amount);
        Objects.requireNonNull(paymentStatus);
        Objects.requireNonNull(outstandingAmount);
        if (quantity < 0 || amount.signum() < 0 || outstandingAmount.signum() < 0
                || outstandingAmount.compareTo(amount) > 0) {
            throw new IllegalArgumentException("Purchase quantity and amount cannot be negative");
        }
    }

    public PurchaseRecord(
            String reference,
            LocalDate purchaseDate,
            String products,
            int quantity,
            BigDecimal amount,
            PaymentStatus paymentStatus) {
        this(reference, purchaseDate, products, quantity, amount, paymentStatus,
                paymentStatus == PaymentStatus.PAID ? BigDecimal.ZERO : amount);
    }

    public enum PaymentStatus {
        PAID("Paid"),
        PENDING("Pending"),
        PARTIAL("Partially paid");

        private final String label;

        PaymentStatus(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }
}
