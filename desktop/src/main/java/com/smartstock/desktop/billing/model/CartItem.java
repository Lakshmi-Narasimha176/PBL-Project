package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;
import java.util.Objects;

public record CartItem(Product product, BigDecimal quantity) {
    public CartItem {
        Objects.requireNonNull(product, "Product is required.");
        Objects.requireNonNull(quantity, "Quantity is required.");
        if (quantity.signum() <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
    }
}
