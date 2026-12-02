package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.util.List;

public record CreateSaleRequest(
        List<SaleItemRequest> items,
        BigDecimal discountAmount,
        BigDecimal taxRate,
        String paymentMethod) {
    public CreateSaleRequest {
        items = items == null ? null : List.copyOf(items);
    }
}
