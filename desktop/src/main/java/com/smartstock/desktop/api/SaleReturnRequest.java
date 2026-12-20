package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.util.List;

public record SaleReturnRequest(String reason, List<Item> items) {
    public record Item(Long saleItemId, BigDecimal quantity) {}
}
