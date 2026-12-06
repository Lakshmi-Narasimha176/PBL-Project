package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.util.List;

public record SaleRequest(List<Item> items, BigDecimal discountAmount, BigDecimal taxRate, String paymentMethod) {
    public record Item(Long productId, BigDecimal quantity, BigDecimal unitPrice) {}
}
