package com.smartstock.market;

import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.Shop;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;

/** Provider-independent validated observation; original units and the provider's price definition are retained. */
public record MarketObservation(
        String provider, String sourceRecordId, String priceDefinition, String currency,
        String commodity, String state, String marketArea, String marketName,
        BigDecimal price, String originalUnit, LocalDate observationDate, Instant sourceTimestamp,
        BigDecimal minPrice, BigDecimal maxPrice, BigDecimal arrivalQuantity, String arrivalUnit,
        String productType, String brand, String packSize) {
    public MarketObservation {
        provider = required(provider, "provider");
        commodity = required(commodity, "commodity");
        marketArea = required(marketArea, "market area");
        marketName = required(marketName, "market name");
        originalUnit = required(originalUnit, "unit");
        priceDefinition = required(priceDefinition, "price definition");
        currency = required(currency, "currency").toUpperCase(Locale.ROOT);
        if (!currency.matches("[A-Z]{3}")) throw new IllegalArgumentException("Currency must be a three-letter code.");
        if (price == null || price.signum() < 0) throw new IllegalArgumentException("Price must be nonnegative.");
        if (observationDate == null) throw new IllegalArgumentException("Observation date is required.");
        if (sourceTimestamp == null) throw new IllegalArgumentException("Source timestamp is required.");
        if (minPrice != null && minPrice.signum() < 0 || maxPrice != null && maxPrice.signum() < 0
                || minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new IllegalArgumentException("Price range is invalid.");
        }
        if (sourceRecordId != null) sourceRecordId = sourceRecordId.trim();
    }

    public MarketPrice toEntity(Shop shop) {
        MarketPrice row = new MarketPrice(shop, commodity, marketArea, marketName,
                price, originalUnit, observationDate, provider, sourceTimestamp);
        MarketPriceNormalizer.Result normalized = "INR".equals(currency)
                ? MarketPriceNormalizer.normalize(price, originalUnit) : null;
        if (normalized != null) row.recordNormalization(normalized.price(), normalized.unit(), normalized.factor(), MarketPriceNormalizer.RULE_VERSION);
        row.recordSourceDetails(sourceRecordId, priceDefinition, state, currency);
        row.enrichDetails(minPrice, maxPrice, arrivalQuantity, arrivalUnit,
                productType == null || productType.isBlank() ? "COMMODITY" : productType, brand, packSize);
        return row;
    }

    private static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Observation " + label + " is required.");
        return value.trim();
    }
}
