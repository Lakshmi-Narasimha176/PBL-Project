package com.smartstock.market;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record MarketPriceResponse(Long id, String commodity, String marketArea, String marketName,
        BigDecimal price, String unit, LocalDate priceDate, String source, Instant sourceTimestamp,
        boolean stale, BigDecimal changeFromPrevious, BigDecimal changePercent,
        BigDecimal normalizedPrice, String normalizedUnit, BigDecimal normalizationFactor,
        String normalizationRuleVersion, String sourceRecordId, String priceDefinition,
        String state, String currency, BigDecimal minPrice, BigDecimal maxPrice) { }
