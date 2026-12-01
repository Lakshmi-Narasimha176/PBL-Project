package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record PurchaseTransaction(
        String purchaseId,
        LocalDate purchaseDate,
        long productId,
        BigDecimal quantity,
        BigDecimal unitCost) {

    public PurchaseTransaction {
        if (purchaseId == null || purchaseId.isBlank()) {
            throw new IllegalArgumentException("Purchase ID is required.");
        }
        Objects.requireNonNull(purchaseDate, "Purchase date is required.");
        if (productId <= 0) {
            throw new IllegalArgumentException("Product ID must be positive.");
        }
        Objects.requireNonNull(quantity, "Purchase quantity is required.");
        Objects.requireNonNull(unitCost, "Unit cost is required.");
        if (quantity.signum() <= 0 || unitCost.signum() < 0) {
            throw new IllegalArgumentException("Purchase quantity must be positive and unit cost non-negative.");
        }
    }

    public BigDecimal amount() {
        return quantity.multiply(unitCost);
    }
}
