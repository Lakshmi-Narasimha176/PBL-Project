package com.smartstock.desktop.supplier.model;

import java.math.BigDecimal;

public record SupplierStatistics(
        int totalSuppliers,
        int activeSuppliers,
        int inactiveSuppliers,
        int suppliersWithPendingPayments,
        int totalPurchases,
        BigDecimal totalPurchaseValue,
        BigDecimal pendingPaymentAmount) {
}
