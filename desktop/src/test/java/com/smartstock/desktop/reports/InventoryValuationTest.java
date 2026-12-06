package com.smartstock.desktop.reports;

import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.reports.service.InventoryValuation;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class InventoryValuationTest {
    @Test void valuesKnownCostsAndMarksMissingCostsWithoutTreatingThemAsZero() {
        var result = InventoryValuation.calculate(List.of(product(1, "3", "1.2350", true),
                product(2, "2", null, true), product(3, "50", "9", false)));
        assertEquals(new BigDecimal("5"), result.totalStock());
        assertEquals(new BigDecimal("3.71"), result.knownStockValue());
        assertEquals(1, result.productsMissingCost());
        assertFalse(result.complete());
    }

    @Test void emptyInventoryHasACompleteZeroValuation() {
        var result = InventoryValuation.calculate(List.of());
        assertEquals(BigDecimal.ZERO, result.totalStock());
        assertEquals(new BigDecimal("0.00"), result.knownStockValue());
        assertTrue(result.complete());
    }

    private static ProductInfo product(long id, String stock, String cost, boolean active) {
        return new ProductInfo(id, "p" + id, "", "", "unit",
                cost == null ? null : new BigDecimal(cost), BigDecimal.ONE,
                BigDecimal.ZERO, active, new BigDecimal(stock), false);
    }
}
