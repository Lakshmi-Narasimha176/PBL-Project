package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.api.SaleInfo;
import com.smartstock.desktop.api.SaleRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;

/** Checks that the persisted response describes the exact sale request before checkout is finalized. */
public final class SaleResponseValidator {
    private SaleResponseValidator() {}

    public static boolean matches(SaleRequest request, SaleInfo response) {
        if (request == null || response == null || request.items() == null || request.items().isEmpty()
                || response.id() == null || response.soldAt() == null || response.items() == null
                || response.subtotal() == null || response.discountAmount() == null || response.taxRate() == null
                || response.taxAmount() == null || response.totalAmount() == null
                || response.paymentMethod() == null || request.discountAmount() == null || request.taxRate() == null
                || request.paymentMethod() == null || request.items().size() != response.items().size()) {
            return false;
        }
        if (!request.paymentMethod().equalsIgnoreCase(response.paymentMethod().trim())
                || request.discountAmount().compareTo(response.discountAmount()) != 0
                || request.taxRate().compareTo(response.taxRate()) != 0) return false;

        List<SaleRequest.Item> expected = request.items().stream()
                .sorted(Comparator.comparing(SaleRequest.Item::productId)).toList();
        List<SaleInfo.Item> actual = response.items().stream()
                .sorted(Comparator.comparing(SaleInfo.Item::productId,
                        Comparator.nullsFirst(Comparator.naturalOrder()))).toList();
        BigDecimal subtotal = BigDecimal.ZERO;
        for (int i = 0; i < expected.size(); i++) {
            SaleRequest.Item wanted = expected.get(i);
            SaleInfo.Item found = actual.get(i);
            if (wanted.productId() == null || wanted.quantity() == null || wanted.unitPrice() == null
                    || found.productId() == null || found.quantity() == null || found.unitPrice() == null
                    || found.lineTotal() == null || found.productName() == null || found.productName().isBlank()
                    || found.unit() == null || found.unit().isBlank()
                    || !wanted.productId().equals(found.productId())
                    || wanted.quantity().compareTo(found.quantity()) != 0
                    || wanted.unitPrice().compareTo(found.unitPrice()) != 0) return false;
            BigDecimal lineTotal = wanted.quantity().multiply(wanted.unitPrice()).setScale(4, RoundingMode.HALF_UP);
            if (lineTotal.compareTo(found.lineTotal()) != 0) return false;
            subtotal = subtotal.add(lineTotal);
        }
        if (subtotal.compareTo(response.subtotal()) != 0) return false;
        BigDecimal taxable = subtotal.subtract(request.discountAmount());
        if (taxable.signum() < 0) return false;
        BigDecimal tax = taxable.multiply(request.taxRate()).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        BigDecimal total = taxable.add(tax).setScale(4, RoundingMode.HALF_UP);
        return tax.compareTo(response.taxAmount()) == 0 && total.compareTo(response.totalAmount()) == 0;
    }
}
