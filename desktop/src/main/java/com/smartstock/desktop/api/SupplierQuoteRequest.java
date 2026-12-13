package com.smartstock.desktop.api;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SupplierQuoteRequest(Long supplierId, Long productId, BigDecimal unitPrice,
        BigDecimal availableQuantity, int leadTimeDays, LocalDate quoteDate, LocalDate validUntil) {
}
