package com.smartstock.desktop.billing.model;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public record BillingTotals(
        List<InvoiceItem> items,
        BigDecimal subtotal,
        BigDecimal discount,
        BigDecimal taxableAmount,
        BigDecimal tax,
        BigDecimal grandTotal,
        Map<BigDecimal, BigDecimal> taxByRate) {

    public BillingTotals {
        items = List.copyOf(items);
        taxByRate = Map.copyOf(taxByRate);
    }
}
