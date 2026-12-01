package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.util.Objects;

public record InventorySnapshot(
        long productId,
        BigDecimal openingQuantity,
        BigDecimal availableQuantity) {

    public InventorySnapshot(long productId, BigDecimal availableQuantity) {
        this(productId, availableQuantity, availableQuantity);
    }

    public InventorySnapshot {
        if (productId <= 0) {
            throw new IllegalArgumentException("Product ID must be positive.");
        }
        Objects.requireNonNull(openingQuantity, "Opening quantity is required.");
        Objects.requireNonNull(availableQuantity, "Available quantity is required.");
        if (openingQuantity.signum() < 0 || availableQuantity.signum() < 0) {
            throw new IllegalArgumentException("Inventory quantities cannot be negative.");
        }
    }
}
