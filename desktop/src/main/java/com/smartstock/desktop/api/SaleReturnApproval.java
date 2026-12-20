package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.util.List;

public record SaleReturnApproval(String paymentMethod, List<Item> items) {
    public record Item(Long saleItemId, BigDecimal approvedQuantity, BigDecimal restockQuantity, String quarantineReason) {
        public Item(Long saleItemId, BigDecimal approvedQuantity, BigDecimal restockQuantity) {
            this(saleItemId, approvedQuantity, restockQuantity, "DAMAGED");
        }
    }
}
