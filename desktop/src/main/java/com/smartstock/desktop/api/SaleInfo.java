package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SaleInfo(Long id, Instant soldAt, BigDecimal subtotal, BigDecimal discountAmount,
        BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount, String paymentMethod, List<Item> items) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(Long saleItemId, Long productId, String productName, int lineNumber, BigDecimal quantity,
            String unit, BigDecimal unitPrice, BigDecimal lineTotal) {
        public Item(Long productId, String productName, int lineNumber, BigDecimal quantity,
                String unit, BigDecimal unitPrice, BigDecimal lineTotal) {
            this(null, productId, productName, lineNumber, quantity, unit, unitPrice, lineTotal);
        }
    }
}
