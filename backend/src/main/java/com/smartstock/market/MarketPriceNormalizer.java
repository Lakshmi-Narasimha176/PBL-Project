package com.smartstock.market;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Conservative unit-rate conversion. The factor converts an original unit price to INR per canonical unit. */
public final class MarketPriceNormalizer {
    public static final String RULE_VERSION = "market-units-v1";
    private MarketPriceNormalizer() { }

    public record Result(BigDecimal price, String unit, BigDecimal factor) { }

    public static Result normalize(BigDecimal price, String rawUnit) {
        if (price == null || rawUnit == null || rawUnit.isBlank() || price.signum() < 0) return null;
        String unit = rawUnit.trim().toLowerCase(Locale.ROOT).replace(" ", "");
        return switch (unit) {
            case "kg", "kilogram", "kilograms" -> converted(price, "kg", BigDecimal.ONE);
            case "g", "gm", "gram", "grams" -> converted(price, "kg", new BigDecimal("1000"));
            case "quintal", "quintals", "qtl", "q" -> converted(price, "kg", new BigDecimal("0.01"));
            case "l", "litre", "liter", "litres", "liters" -> converted(price, "l", BigDecimal.ONE);
            case "ml", "millilitre", "milliliter", "millilitres", "milliliters" -> converted(price, "l", new BigDecimal("1000"));
            default -> null; // Packs, pieces, unknown units and mass/volume crossovers need explicit evidence.
        };
    }

    private static Result converted(BigDecimal price, String unit, BigDecimal factor) {
        return new Result(price.multiply(factor).setScale(4, RoundingMode.HALF_UP), unit, factor);
    }
}
