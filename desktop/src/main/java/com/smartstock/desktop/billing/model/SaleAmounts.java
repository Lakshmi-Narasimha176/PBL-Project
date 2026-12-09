package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;

public record SaleAmounts(
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxableAmount,
        BigDecimal taxAmount,
        BigDecimal grandTotal) {
}
