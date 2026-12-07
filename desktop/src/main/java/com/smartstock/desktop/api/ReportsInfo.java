package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ReportsInfo(Instant from, Instant to, Sales sales, Purchases purchases,
        boolean costOfGoodsSoldAvailable, String profitUnavailableReason) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Sales(BigDecimal revenue, long transactionCount, List<Daily> byDay,
            List<Payment> byPaymentMethod, List<ProductSales> bestSellers) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Purchases(BigDecimal expenditure, long purchaseCount, List<Daily> byDay,
            List<SupplierPurchases> bySupplier) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Daily(LocalDate date, BigDecimal amount, long count) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Payment(String method, BigDecimal amount, long count) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductSales(Long productId, String name, String sku, BigDecimal quantity, BigDecimal revenue) {}
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SupplierPurchases(String supplier, BigDecimal amount, long count) {}
}
