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
            Map.entry("holi", Set.of("colour", "color", "gulal", "pichkari", "sweet", "snack", "dairy", "milk", "flour", "oil", "sugar")),
            Map.entry("eid", Set.of("vermicelli", "sevai", "date", "rice", "flour", "oil", "ghee", "milk", "sugar", "spice")),
            Map.entry("ramzan", Set.of("vermicelli", "sevai", "date", "rice", "flour", "oil", "ghee", "milk", "sugar", "spice")),
            Map.entry("pongal", Set.of("rice", "jaggery", "gur", "milk", "ghee", "lentil", "sugar", "sesame", "til")),
            Map.entry("sankranti", Set.of("sesame", "til", "jaggery", "gur", "peanut", "rice", "ghee", "sugar", "milk")),
            Map.entry("onam", Set.of("rice", "banana", "coconut", "spice", "vegetable", "lentil")),
            Map.entry("vishu", Set.of("rice", "banana", "coconut", "spice", "vegetable", "lentil")),
            Map.entry("navratri", Set.of("flour", "potato", "oil", "sugar", "dairy", "milk", "ghee", "dry fruit")),
            Map.entry("dussehra", Set.of("sweet", "snack", "namkeen", "ghee", "oil", "sugar", "flour", "rice", "dry fruit")),
            Map.entry("durga", Set.of("sweet", "snack", "rice", "oil", "ghee", "sugar", "flour", "spice")),
            Map.entry("ganesh", Set.of("jaggery", "gur", "coconut", "rice", "flour", "ghee", "sugar", "sweet", "milk", "banana")),
            Map.entry("ugadi", Set.of("jaggery", "gur", "rice", "lentil", "oil", "ghee", "coconut", "banana", "sugar", "spice")),
            Map.entry("gudi padwa", Set.of("jaggery", "gur", "rice", "lentil", "oil", "ghee", "sugar", "sweet")),
            Map.entry("shivaratri", Set.of("milk", "dairy", "sugar", "dry fruit", "banana", "potato", "ghee")),
            Map.entry("janmashtami", Set.of("milk", "butter", "ghee", "sugar", "dairy", "sweet", "dry fruit", "banana")),
            Map.entry("raksha bandhan", Set.of("sweet", "chocolate", "dry fruit", "snack", "sugar", "ghee")),
            Map.entry("rakhi", Set.of("sweet", "chocolate", "dry fruit", "snack", "sugar", "ghee")),
            Map.entry("lohri", Set.of("peanut", "groundnut", "sesame", "til", "jaggery", "gur", "snack", "sweet")),
            Map.entry("baisakhi", Set.of("wheat", "flour", "rice", "ghee", "sugar", "jaggery", "gur", "sweet", "snack")),
            Map.entry("vasant panchami", Set.of("rice", "sugar", "ghee", "sweet", "milk", "dry fruit")),
            Map.entry("rajyotsava", Set.of("sweet", "snack", "namkeen", "rice", "sugar", "ghee", "banana", "coconut")),
            Map.entry("karaga", Set.of("rice", "jaggery", "gur", "coconut", "banana", "ghee", "milk", "flower")),
            Map.entry("dasara", Set.of("sweet", "snack", "namkeen", "ghee", "oil", "sugar", "flour", "rice", "dry fruit")),
            Map.entry("varalakshmi", Set.of("banana", "coconut", "rice", "jaggery", "gur", "lentil", "ghee", "milk", "sugar", "sweet")),
            Map.entry("chhath", Set.of("wheat", "flour", "jaggery", "gur", "rice", "banana", "coconut", "ghee", "sugar", "dry fruit")),
            Map.entry("bihu", Set.of("rice", "jaggery", "gur", "sesame", "til", "milk", "sweet", "snack", "coconut")),
            Map.entry("bathukamma", Set.of("rice", "sesame", "til", "jaggery", "gur", "peanut", "groundnut", "sugar", "sweet")),
            Map.entry("bonalu", Set.of("rice", "jaggery", "gur", "milk", "coconut", "banana", "ghee", "spice")),
            Map.entry("rath yatra", Set.of("rice", "lentil", "coconut", "banana", "ghee", "jaggery", "gur", "sugar", "sweet")),
            Map.entry("akshaya tritiya", Set.of("rice", "ghee", "sugar", "jaggery", "gur", "sweet", "dry fruit", "banana")),
            Map.entry("teej", Set.of("flour", "sugar", "ghee", "milk", "sweet", "dry fruit")),
            Map.entry("karwa chauth", Set.of("sweet", "dry fruit", "milk", "sugar", "ghee", "vermicelli", "flour")),
            Map.entry("christmas", Set.of("cake", "flour", "sugar", "butter", "chocolate", "dry fruit", "milk")),
            Map.entry("new year", Set.of("cake", "flour", "sugar", "butter", "chocolate", "sweet", "snack", "namkeen", "drink", "juice", "cold drink", "beverage", "dry fruit", "rice", "oil", "onion", "tomato", "vegetable")));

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
                }).map(Product::getId).filter(java.util.Objects::nonNull).distinct().limit(20).toList();
    }

    static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
