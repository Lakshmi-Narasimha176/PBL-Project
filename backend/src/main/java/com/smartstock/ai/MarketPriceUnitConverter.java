package com.smartstock.ai;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Converts observed market prices only when both units and any pack sizes are explicit. */
final class MarketPriceUnitConverter {
    private static final Pattern PACK_SIZE = Pattern.compile(
            "(?i)(\\d+(?:\\.\\d+)?)\\s*(kilograms?|kg|grams?|g|litres?|liters?|l|millilitres?|milliliters?|ml)\\b");

    private MarketPriceUnitConverter() { }

    static BigDecimal convert(BigDecimal price, String sourceUnit, String sourcePackSize,
            String targetUnit, String targetDescription) {
        if (price == null || sourceUnit == null || targetUnit == null) return null;
        Unit source = unit(sourceUnit);
        Unit target = unit(targetUnit);
        if (source == null && isPack(sourceUnit)) source = packUnit(sourcePackSize);
        if (target == null && isPack(targetUnit)) target = packUnit(targetDescription);
        if (source == null || target == null || !source.dimension().equals(target.dimension())) return null;

        // Canonical units are kg for mass and litre for volume.
        BigDecimal canonicalPrice = price.divide(source.canonicalAmount(), 12, RoundingMode.HALF_UP);
        return canonicalPrice.multiply(target.canonicalAmount()).setScale(8, RoundingMode.HALF_UP);
    }

    private static Unit packUnit(String description) {
        if (description == null) return null;
        Matcher matcher = PACK_SIZE.matcher(description);
        if (!matcher.find()) return null;
        BigDecimal amount = new BigDecimal(matcher.group(1));
        Unit contained = unit(matcher.group(2));
        if (contained == null || amount.signum() <= 0) return null;
        return new Unit(contained.dimension(), amount.multiply(contained.canonicalAmount()));
    }

    private static Unit unit(String raw) {
        String value = raw.toLowerCase(Locale.ROOT).replace(" ", "").trim();
        return switch (value) {
            case "kg", "kilogram", "kilograms" -> new Unit("mass", BigDecimal.ONE);
            case "g", "gram", "grams" -> new Unit("mass", new BigDecimal("0.001"));
            case "quintal", "quintals", "qtl" -> new Unit("mass", new BigDecimal("100"));
            case "l", "litre", "litres", "liter", "liters" -> new Unit("volume", BigDecimal.ONE);
            case "ml", "millilitre", "millilitres", "milliliter", "milliliters" -> new Unit("volume", new BigDecimal("0.001"));
            case "each", "unit", "units", "piece", "pieces", "pc", "pcs" -> new Unit("count", BigDecimal.ONE);
            default -> null;
        };
    }

    private static boolean isPack(String raw) {
        String value = raw.toLowerCase(Locale.ROOT).trim();
        return value.equals("pack") || value.equals("packs");
    }

    private record Unit(String dimension, BigDecimal canonicalAmount) { }
}
