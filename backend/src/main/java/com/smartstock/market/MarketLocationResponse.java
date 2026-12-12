package com.smartstock.market;

import java.time.LocalDate;

public record MarketLocationResponse(String marketArea, String marketName, LocalDate latestPriceDate,
        String source, boolean stale, String localityMatch) { }
