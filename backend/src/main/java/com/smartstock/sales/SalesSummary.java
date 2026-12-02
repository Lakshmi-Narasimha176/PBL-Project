package com.smartstock.sales;
import java.math.BigDecimal;
public record SalesSummary(BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal totalAmount, long saleCount) {}
