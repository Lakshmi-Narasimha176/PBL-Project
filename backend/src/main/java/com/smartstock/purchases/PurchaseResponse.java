package com.smartstock.purchases;

import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.PurchaseStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record PurchaseResponse(
        Long id,
        Long supplierId,
        String supplierName,
        Instant purchasedAt,
        String invoiceNumber,
        LocalDate invoiceDate,
        PaymentStatus paymentStatus,
        String paymentMethod,
        String notes,
        PurchaseStatus status,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal additionalCharges,
        BigDecimal totalAmount,
        List<Item> items,
        Instant createdAt,
        Instant updatedAt,
        boolean invoiceDocumentAttached) {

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
            List<StockReference> stockMovements,
            String suggestedBatchNumber,
            LocalDate suggestedExpiryDate) {
        public Item(Long id, Long productId, String productName, String sku, int lineNumber,
                BigDecimal quantity, BigDecimal receivedQuantity, BigDecimal remainingQuantity,
                String unit, BigDecimal unitCost, BigDecimal discountAmount, BigDecimal taxRate,
                BigDecimal taxAmount, BigDecimal lineTotal, List<StockReference> stockMovements) {
            this(id, productId, productName, sku, lineNumber, quantity, receivedQuantity,
                    remainingQuantity, unit, unitCost, discountAmount, taxRate, taxAmount,
                    lineTotal, stockMovements, null, null);
        }
    }

    public record StockReference(Long movementId, BigDecimal quantityAdded, Instant recordedAt) {
    }
}
