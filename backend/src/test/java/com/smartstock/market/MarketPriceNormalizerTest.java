package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MarketPriceNormalizerTest {
    @Test void convertsQuintalPriceToKilograms() {
        var result = MarketPriceNormalizer.normalize(new BigDecimal("2500"), "quintal");
        assertEquals("25.0000", result.price().toPlainString());
        assertEquals("kg", result.unit());
        assertEquals("0.01", result.factor().toPlainString());
    }
    @Test void convertsGramAndMillilitreRatesToCanonicalUnits() {
        assertEquals("1250.0000", MarketPriceNormalizer.normalize(new BigDecimal("1.25"), "g").price().toPlainString());
        var volume = MarketPriceNormalizer.normalize(new BigDecimal("0.08"), "ml");
        assertEquals("80.0000", volume.price().toPlainString());
        assertEquals("l", volume.unit());
    }
    @Test void leavesAmbiguousPackPieceAndUnknownUnitsUnnormalized() {
        assertNull(MarketPriceNormalizer.normalize(new BigDecimal("25"), "pack"));
        assertNull(MarketPriceNormalizer.normalize(new BigDecimal("25"), "piece"));
        assertNull(MarketPriceNormalizer.normalize(new BigDecimal("25"), "scoop"));
    }
    @Test void rejectsMissingOrNegativeInputsAndRoundsToFourPlaces() {
        assertNull(MarketPriceNormalizer.normalize(null, "kg"));
        assertNull(MarketPriceNormalizer.normalize(new BigDecimal("-1"), "kg"));
        assertEquals("0.3333", MarketPriceNormalizer.normalize(new BigDecimal("0.333333"), "kg").price().toPlainString());
    }
}
