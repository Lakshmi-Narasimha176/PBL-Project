package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

public record Product(
        long id,
        String name,
        String sku,
        String category,
        BigDecimal purchasePrice,
        BigDecimal sellingPrice,
        BigDecimal availableQuantity,
        BigDecimal minimumStock,
        int supplierLeadDays,
        BigDecimal safetyStock,
        LocalDate expiryDate) {

    public Product {
        if (id <= 0) {
            throw new IllegalArgumentException("Product ID must be positive.");
        }
        name = requireText(name, "Product name");
        sku = requireText(sku, "Product SKU");
        category = requireText(category, "Product category");
        purchasePrice = nonNegative(purchasePrice, "Purchase price");
        sellingPrice = nonNegative(sellingPrice, "Selling price");
        availableQuantity = nonNegative(availableQuantity, "Available quantity");
        minimumStock = nonNegative(minimumStock, "Minimum stock");
        safetyStock = nonNegative(safetyStock, "Safety stock");
        if (supplierLeadDays < 0) {
            throw new IllegalArgumentException("Supplier lead time cannot be negative.");
        }
    }

    private static String requireText(String value, String label) {
        Objects.requireNonNull(value, label + " is required.");
        if (value.isBlank()) {
            throw new IllegalArgumentException(label + " cannot be blank.");
        }
        return value;
    }

    private static BigDecimal nonNegative(BigDecimal value, String label) {
        Objects.requireNonNull(value, label + " is required.");
        if (value.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative.");
        }
        return value;
    }
}
