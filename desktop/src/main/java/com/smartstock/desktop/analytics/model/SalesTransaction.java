package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record SalesTransaction(
        String transactionId,
        LocalDate transactionDate,
        long productId,
        int unitsSold,
        int returnedUnits,
        BigDecimal discountAmount) {

    public SalesTransaction {
        if (transactionId == null || transactionId.isBlank()) {
            throw new IllegalArgumentException("Transaction ID is required.");
        }
        Objects.requireNonNull(transactionDate, "Transaction date is required.");
        if (productId <= 0 || unitsSold <= 0 || returnedUnits < 0 || returnedUnits > unitsSold) {
            throw new IllegalArgumentException("Invalid product or transaction quantity.");
        }
        Objects.requireNonNull(discountAmount, "Discount amount is required.");
        if (discountAmount.signum() < 0) {
            throw new IllegalArgumentException("Discount amount cannot be negative.");
        }
    }
}
