package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;
import java.util.Objects;

public record Product(
        long id,
        String name,
        String category,
        String sku,
        String unit,
        BigDecimal sellingPrice,
        BigDecimal availableStock,
        BigDecimal taxRatePercent,
        BigDecimal discountRatePercent) {

    public Product {
        if (id <= 0) {
            throw new IllegalArgumentException("Product ID must be positive.");
        }
        name = requireText(name, "Product name");
        category = requireText(category, "Product category");
        sku = requireText(sku, "Product SKU");
        unit = requireText(unit, "Product unit");
        sellingPrice = nonNegative(sellingPrice, "Selling price");
        availableStock = nonNegative(availableStock, "Available stock");
        taxRatePercent = percentage(taxRatePercent, "Tax rate");
        discountRatePercent = percentage(discountRatePercent, "Discount rate");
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

    private static BigDecimal percentage(BigDecimal value, String label) {
        BigDecimal percentage = nonNegative(value, label);
        if (percentage.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException(label + " cannot exceed 100%.");
        }
        return percentage;
    }
}
