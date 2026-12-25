package com.smartstock.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Instant;
import java.util.List;

public record ReportsResponse(Instant from, Instant to, Sales sales, Purchases purchases,
        boolean costOfGoodsSoldAvailable, String profitUnavailableReason, ProfitAndLoss profitAndLoss) {
    public ReportsResponse(Instant from, Instant to, Sales sales, Purchases purchases,
            boolean costOfGoodsSoldAvailable, String profitUnavailableReason) {
        this(from, to, sales, purchases, costOfGoodsSoldAvailable, profitUnavailableReason, null);
    }
    public record Sales(BigDecimal revenue, long transactionCount, List<Daily> byDay,
            List<Payment> byPaymentMethod, List<ProductSales> bestSellers) {}
    public record Purchases(BigDecimal expenditure, long purchaseCount, List<Daily> byDay,
            List<SupplierPurchases> bySupplier) {}
    public record Daily(LocalDate date, BigDecimal amount, long count) {}
    public record Payment(String method, BigDecimal amount, long count) {}
    public record ProductSales(Long productId, String name, String sku, BigDecimal quantity, BigDecimal revenue) {}
    public record SupplierPurchases(String supplier, BigDecimal amount, long count) {}
    public record ProfitAndLoss(BigDecimal revenueExcludingTaxAndDiscount, BigDecimal costOfGoodsSold,
            BigDecimal grossProfit, BigDecimal grossProfitMarginPercent,
            List<ProductProfitability> byProduct) {}
    public record ProductProfitability(Long productId, String name, String sku, BigDecimal quantity,
            BigDecimal lineRevenueBeforeInvoiceDiscount, BigDecimal costOfGoodsSold,
            BigDecimal grossProfitBeforeInvoiceDiscount) {}
}
