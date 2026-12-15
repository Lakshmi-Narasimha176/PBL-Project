package com.smartstock.sales;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
public record SaleResponse(Long id, Instant soldAt, BigDecimal subtotal, BigDecimal discountAmount,
        BigDecimal taxRate, BigDecimal taxAmount, BigDecimal totalAmount, String paymentMethod, List<Item> items) {
    public record Item(Long saleItemId, Long productId, String productName, int lineNumber, BigDecimal quantity,
            BigDecimal returnedQuantity, String unit, BigDecimal unitPrice, BigDecimal lineTotal) {
        public Item(Long productId, String productName, int lineNumber, BigDecimal quantity,
                String unit, BigDecimal unitPrice, BigDecimal lineTotal) {
            this(null, productId, productName, lineNumber, quantity, BigDecimal.ZERO, unit, unitPrice, lineTotal);
        }
    }
}
