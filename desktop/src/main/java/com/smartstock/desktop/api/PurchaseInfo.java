package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseInfo(
        Long id,
        Long supplierId,
        String supplierName,
        Instant purchasedAt,
        String invoiceNumber,
        LocalDate invoiceDate,
        String paymentStatus,
        String paymentMethod,
        String notes,
        String status,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal additionalCharges,
        BigDecimal totalAmount,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt) {

    public record Item(
            Long id,
            Long productId,
            String productName,
            String sku,
            int lineNumber,
            BigDecimal quantity,
            BigDecimal receivedQuantity,
            BigDecimal remainingQuantity,
            String unit,
            BigDecimal unitCost,
            BigDecimal discountAmount,
            BigDecimal taxRate,
            BigDecimal taxAmount,
            BigDecimal lineTotal,
            String suggestedBatchNumber,
            LocalDate suggestedExpiryDate) {
        public Item(Long id, Long productId, String productName, String sku, int lineNumber,
                BigDecimal quantity, BigDecimal receivedQuantity, BigDecimal remainingQuantity,
                String unit, BigDecimal unitCost, BigDecimal discountAmount, BigDecimal taxRate,
                BigDecimal taxAmount, BigDecimal lineTotal) {
            this(id, productId, productName, sku, lineNumber, quantity, receivedQuantity,
                    remainingQuantity, unit, unitCost, discountAmount, taxRate, taxAmount, lineTotal,
                    null, null);
        }
    }
}
