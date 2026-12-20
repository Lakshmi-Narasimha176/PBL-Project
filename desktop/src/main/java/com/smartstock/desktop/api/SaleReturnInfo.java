package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record SaleReturnInfo(Long id, Long saleId, String status, String reason, Instant createdAt,
        List<Item> items, Refund refund) {
    public record Item(Long saleItemId, String productName, BigDecimal requestedQuantity,
            BigDecimal approvedQuantity, BigDecimal subtotalRefunded, BigDecimal discountReversed,
            BigDecimal taxReversed, BigDecimal refundAmount, List<Allocation> allocations) {}
    public record Allocation(Long sourceAllocationId, Long inventoryBatchId, BigDecimal quantity,
            BigDecimal unitCost, String disposition, String quarantineReason) {}
    public record Refund(Long id, BigDecimal amount, String paymentMethod, String status,
            String reason, String failureReason, String externalReference, Instant createdAt, Instant settledAt) {}
}
