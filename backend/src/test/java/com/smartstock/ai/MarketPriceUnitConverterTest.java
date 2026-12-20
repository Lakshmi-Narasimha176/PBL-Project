package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MarketPriceUnitConverterTest {
    @Test
    void convertsMassAndVolumeUnits() {
        assertPrice("25", "2500", "quintal", null, "kg", null);
        assertPrice("0.025", "2500", "quintal", null, "g", null);
        assertPrice("0.001", "1", "kg", null, "g", null);
        assertPrice("1000", "1", "g", null, "kg", null);
        assertPrice("2", "0.002", "ml", null, "litre", null);
        assertPrice("0.5", "0.0005", "ml", null, "l", null);
        assertPrice("0.001", "1", "litre", null, "ml", null);
        assertPrice("4", "4", "each", null, "unit", null);
    }

    @Test
    void convertsExplicitPacksAndRejectsUnknownPackSizes() {
        assertPrice("80", "40", "pack", "500 g", "kg", "Rice");
        assertPrice("50", "100", "kg", null, "pack", "Rice 500 g");
        assertPrice("50", "100", "litre", null, "pack", "Oil 500 ml");
        assertNull(MarketPriceUnitConverter.convert(new BigDecimal("40"), "pack", null, "kg", "Rice"));
        assertNull(MarketPriceUnitConverter.convert(new BigDecimal("40"), "pack", "500 g", "pack", "Rice"));
        assertNull(MarketPriceUnitConverter.convert(new BigDecimal("40"), "kg", null, "litre", null));
    }

    private static void assertPrice(String expected, String price, String sourceUnit, String sourcePack,
            String targetUnit, String targetDescription) {
        BigDecimal result = MarketPriceUnitConverter.convert(
                new BigDecimal(price), sourceUnit, sourcePack, targetUnit, targetDescription);
        assertTrue(result.compareTo(new BigDecimal(expected)) == 0,
                () -> "Expected " + expected + " but got " + result);
    }
}
