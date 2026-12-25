package com.smartstock.market;

import java.util.Locale;

/** Canonical nearby wholesale markets used only when a shop has not configured one. */
public final class LocalMarketDefaults {
    private LocalMarketDefaults() { }

    public static String forCity(String city) {
        if (city == null || city.isBlank()) return null;
        String normalized = city.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        if (normalized.contains("bengaluru") || normalized.contains("bangalore")) return "KR Market";
        if (normalized.contains("chennai")) return "Koyambedu Market";
        return null;
    }
}
