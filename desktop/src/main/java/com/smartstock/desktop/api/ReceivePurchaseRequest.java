package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record ReceivePurchaseRequest(List<Item> items) {
    public record Item(Long purchaseItemId, BigDecimal receivedQuantity, String batchNumber, LocalDate expiryDate) {
        public Item(Long purchaseItemId, BigDecimal receivedQuantity) {
            this(purchaseItemId, receivedQuantity, null, null);
        }
    }
}
