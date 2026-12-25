package com.smartstock.festival;

import com.smartstock.entities.Product;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Conservative candidate generation only; suggested products never change forecasts before owner save. */
final class FestivalProductMatcher {
    private static final Map<String, Set<String>> EVENT_TERMS = Map.ofEntries(
            Map.entry("diwali", Set.of("sweet", "snack", "namkeen", "ghee", "oil", "rice", "flour", "sugar", "dry fruit")),
            Map.entry("deepavali", Set.of("sweet", "snack", "namkeen", "ghee", "oil", "rice", "flour", "sugar", "dry fruit")),
            Map.entry("holi", Set.of("sweet", "snack", "dairy", "milk", "flour", "oil", "sugar")),
            Map.entry("eid", Set.of("vermicelli", "sevai", "date", "rice", "flour", "oil", "ghee", "milk", "sugar", "spice")),
            Map.entry("ramzan", Set.of("vermicelli", "sevai", "date", "rice", "flour", "oil", "ghee", "milk", "sugar", "spice")),
            Map.entry("pongal", Set.of("rice", "jaggery", "milk", "ghee", "lentil", "sugar")),
            Map.entry("sankranti", Set.of("sesame", "jaggery", "peanut", "rice", "ghee")),
            Map.entry("onam", Set.of("rice", "banana", "coconut", "spice", "vegetable", "lentil")),
            Map.entry("vishu", Set.of("rice", "banana", "coconut", "spice", "vegetable", "lentil")),
            Map.entry("navratri", Set.of("flour", "potato", "oil", "sugar", "dairy")),
            Map.entry("christmas", Set.of("cake", "flour", "sugar", "butter", "chocolate")));

    private FestivalProductMatcher() { }

    static List<Long> suggestions(String eventName, List<Product> catalog) {
        String event = normalize(eventName);
        Set<String> terms = EVENT_TERMS.entrySet().stream()
                .filter(entry -> event.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream()).collect(java.util.stream.Collectors.toSet());
        if (terms.isEmpty()) return List.of();
        return catalog.stream().filter(Product::isActive)
                .filter(product -> {
                    String searchable = normalize(product.getName() + " " + product.getCategory() + " " + product.getMarketCommodity());
                    String padded = " " + searchable + " ";
                    return terms.stream().anyMatch(term -> term.contains(" ")
                            ? padded.contains(" " + term + " ")
                            : java.util.Arrays.stream(searchable.split(" ")).anyMatch(token -> token.startsWith(term)));
                }).map(Product::getId).filter(java.util.Objects::nonNull).distinct().toList();
    }

    static List<String> suggestedProductNames(String eventName) {
        String event = normalize(eventName);
        return EVENT_TERMS.entrySet().stream()
                .filter(entry -> event.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .map(FestivalProductMatcher::displayName)
                .distinct()
                .sorted()
                .toList();
    }

    private static String displayName(String value) {
        return java.util.Arrays.stream(value.split(" "))
                .filter(word -> !word.isBlank())
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                .collect(java.util.stream.Collectors.joining(" "));
    }

    static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
