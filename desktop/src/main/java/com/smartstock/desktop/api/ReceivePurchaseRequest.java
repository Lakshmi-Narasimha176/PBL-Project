package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.util.List;

public record ReceivePurchaseRequest(List<Item> items) {
    public record Item(Long purchaseItemId, BigDecimal receivedQuantity) {
    }
}
