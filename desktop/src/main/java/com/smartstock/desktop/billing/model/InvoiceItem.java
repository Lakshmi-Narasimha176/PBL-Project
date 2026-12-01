package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;

public record InvoiceItem(
        Product product,
        BigDecimal quantity,
        BigDecimal unitPrice,
        BigDecimal lineSubtotal,
        BigDecimal productDiscount,
        BigDecimal billDiscount,
        BigDecimal taxableAmount,
        BigDecimal taxRatePercent,
        BigDecimal taxAmount,
        BigDecimal lineTotal) {

    public BigDecimal totalDiscount() {
        return productDiscount.add(billDiscount);
    }
}
