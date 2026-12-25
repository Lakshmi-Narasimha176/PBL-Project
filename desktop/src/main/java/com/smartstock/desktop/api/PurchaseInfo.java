package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record PurchaseInfo(Long id, Long supplierId, String supplierName, Instant purchasedAt,
        String invoiceNumber, LocalDate invoiceDate, String paymentStatus, String paymentMethod,
        String notes, String status, BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount,
        BigDecimal additionalCharges, BigDecimal totalAmount, List<Item> items, Instant createdAt, Instant updatedAt) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(Long id, Long productId, String productName, String sku, int lineNumber,
            BigDecimal quantity, BigDecimal receivedQuantity, BigDecimal remainingQuantity, String unit,
            BigDecimal unitCost, BigDecimal discountAmount, BigDecimal taxRate, BigDecimal taxAmount,
            BigDecimal lineTotal, List<StockReference> stockMovements) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record StockReference(Long movementId, BigDecimal quantityAdded, Instant recordedAt) { }
}