package com.smartstock.purchases;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SupplierQuoteResponse(Long id, Long supplierId, String supplierName, Long productId,
        boolean supplierActive, String productName, String unit, BigDecimal unitPrice, BigDecimal availableQuantity,
        int leadTimeDays, LocalDate quoteDate, LocalDate validUntil, boolean stale,
        BigDecimal completeDeliveryRate, Integer reliabilitySampleSize, String reliabilityBasis,
        BigDecimal averageActualDeliveryDays, Integer deliveryDurationSampleSize) {
    public SupplierQuoteResponse(Long id, Long supplierId, String supplierName, Long productId,
            boolean supplierActive, String productName, String unit, BigDecimal unitPrice, BigDecimal availableQuantity,
            int leadTimeDays, LocalDate quoteDate, LocalDate validUntil, boolean stale,
            BigDecimal completeDeliveryRate, Integer reliabilitySampleSize, String reliabilityBasis) {
        this(id, supplierId, supplierName, productId, supplierActive, productName, unit, unitPrice, availableQuantity,
                leadTimeDays, quoteDate, validUntil, stale, completeDeliveryRate, reliabilitySampleSize, reliabilityBasis,
                null, null);
    }
}
