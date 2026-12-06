package com.smartstock.desktop.billing.service;

import com.smartstock.desktop.api.SaleInfo;
import com.smartstock.desktop.api.SaleRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaleResponseValidatorTest {
    private final SaleRequest request = new SaleRequest(
            List.of(new SaleRequest.Item(7L, decimal("0.3333"), decimal("10.1234"))),
            decimal("0.2531"), decimal("7.5"), "CASH");

    @Test
    void acceptsPersistedSaleWhenItemsAndFourDecimalTotalsMatch() {
        assertTrue(SaleResponseValidator.matches(request, sale(
                7L, decimal("0.3333"), decimal("10.1234"), decimal("3.3741"),
                decimal("3.3741"), decimal("0.2341"), decimal("3.3551"))));
    }

    @Test
    void rejectsResponseWithDifferentPersistedQuantity() {
        assertFalse(SaleResponseValidator.matches(request, sale(
                7L, decimal("0.5"), decimal("10.1234"), decimal("5.0617"),
                decimal("5.0617"), decimal("0.3606"), decimal("5.1692"))));
    }

    @Test
    void rejectsResponseWithInconsistentTotals() {
        assertFalse(SaleResponseValidator.matches(request, sale(
                7L, decimal("0.3333"), decimal("10.1234"), decimal("3.3741"),
                decimal("3.3741"), decimal("0.2341"), decimal("3.3651"))));
    }

    private static SaleInfo sale(Long productId, BigDecimal quantity, BigDecimal unitPrice,
            BigDecimal lineTotal, BigDecimal subtotal, BigDecimal tax, BigDecimal total) {
        return new SaleInfo(41L, Instant.parse("2026-12-06T08:30:00Z"), subtotal,
                decimal("0.2531"), decimal("7.5"), tax, total, "CASH",
                List.of(new SaleInfo.Item(productId, "Rice", 1, quantity, "kg", unitPrice, lineTotal)));
    }

    private static BigDecimal decimal(String value) { return new BigDecimal(value); }
}
