package com.smartstock.festival;

import com.smartstock.entities.Product;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Festival-first product recommendations generated independently of existing shop inventory.
 * Existing stock is checked only to mark whether an item is already carried or a new opportunity.
 * Recommendations never auto-purchase or modify inventory.
 */
final class FestivalProductMatcher {
    record FestivalProductRecommendation(String name, String category, String reason, boolean inShop) { }

    record DemandItem(String name, String category, String reason, Set<String> matchTerms) { }

    private static final List<Map.Entry<String, List<DemandItem>>> FESTIVAL_DEMAND = List.of(
            Map.entry("new year", List.of(
                    new DemandItem("Cakes & Pastries", "Bakery", "Popular for New Year Eve and Day celebrations", Set.of("cake", "pastry", "bakery")),
                    new DemandItem("Chocolates & Confectionery", "Confectionery", "High gifting and celebration demand", Set.of("chocolate", "candy", "confectionery")),
                    new DemandItem("Snacks & Namkeen", "Snacks", "High demand for gatherings and parties", Set.of("snack", "namkeen", "chips", "mixture", "biscuit")),
                    new DemandItem("Cold Drinks & Juices", "Beverages", "Fast-moving beverages for New Year gatherings", Set.of("drink", "juice", "soda", "beverage", "cola")),
                    new DemandItem("Dry Fruits & Gift Packs", "Dry Fruits", "Popular gifting item for New Year visits", Set.of("dry fruit", "almond", "cashew", "raisin", "gift")),
                    new DemandItem("Party Supplies & Decorations", "Seasonal", "Balloons, candles, and disposable tableware for events", Set.of("party", "balloon", "candle", "plate", "cup")))),
            Map.entry("christmas", List.of(
                    new DemandItem("Plum Cake & Bakery Mixes", "Bakery", "Core seasonal bakery demand for Christmas", Set.of("cake", "plum", "baking", "bakery", "flour")),
                    new DemandItem("Chocolates & Confectionery", "Confectionery", "Popular for gifting and stockings", Set.of("chocolate", "candy", "confectionery")),
                    new DemandItem("Butter, Sugar & Baking Supplies", "Baking", "Used in home baking during Christmas week", Set.of("butter", "sugar", "flour", "vanilla", "cocoa")),
                    new DemandItem("Dry Fruits & Nuts", "Dry Fruits", "Used in plum cakes and gift hampers", Set.of("dry fruit", "almond", "cashew", "raisin", "nut")),
                    new DemandItem("Juices & Party Beverages", "Beverages", "Popular for family dinners and hosting", Set.of("juice", "drink", "beverage", "soda")))),
            Map.entry("diwali", festivalDiwaliItems()),
            Map.entry("deepavali", festivalDiwaliItems()),
            Map.entry("holi", List.of(
                    new DemandItem("Herbal Colours & Gulal", "Seasonal", "Essential Holi celebration item", Set.of("colour", "color", "gulal", "abir")),
                    new DemandItem("Pichkari & Water Balloons", "Seasonal", "Strong seasonal demand for kids and families", Set.of("pichkari", "water gun", "balloon")),
                    new DemandItem("Sweets & Dry Fruits", "Sweets", "High demand for gujiya, mithai, and gifting", Set.of("sweet", "mithai", "gujiya", "dry fruit", "sugar")),
                    new DemandItem("Cold Drinks & Thandai Mix", "Beverages", "Popular festive refreshment", Set.of("thandai", "drink", "juice", "milk")),
                    new DemandItem("Snacks & Namkeen", "Snacks", "Served to visiting guests throughout Holi", Set.of("snack", "namkeen", "chips", "mixture")))),
            Map.entry("eid", festivalEidItems()),
            Map.entry("ramzan", festivalEidItems()),
            Map.entry("pongal", festivalHarvestItems("Pongal")),
            Map.entry("sankranti", festivalHarvestItems("Makar Sankranti")),
            Map.entry("ugadi", List.of(
                    new DemandItem("Jaggery (Gur)", "Staples", "Used in Ugadi Pachadi / Bevu-Bella and festive sweets", Set.of("jaggery", "gur", "bella")),
                    new DemandItem("Raw Rice & Toor Dal", "Grains", "Used in Holige / Obbattu and festive meals", Set.of("rice", "toor", "lentil", "dal")),
                    new DemandItem("Coconut & Bananas", "Puja & Produce", "Essential for Ugadi puja and traditional dishes", Set.of("coconut", "banana")),
                    new DemandItem("Ghee & Cooking Oil", "Oils & Dairy", "Core cooking staple for sweets and feasts", Set.of("ghee", "oil")),
                    new DemandItem("Dry Fruits & Sugar", "Sweets", "Used in festive payasam and sweets", Set.of("dry fruit", "sugar", "cardamom")))),
            Map.entry("gudi padwa", List.of(
                    new DemandItem("Jaggery & Sugar", "Staples", "Used in traditional festive sweets and drinks", Set.of("jaggery", "gur", "sugar")),
                    new DemandItem("Rice, Dal & Flour", "Grains", "Core staples for puran poli and festive meals", Set.of("rice", "dal", "lentil", "flour")),
                    new DemandItem("Ghee & Dry Fruits", "Oils & Dairy", "Popular for traditional sweets and gifting", Set.of("ghee", "dry fruit")))),
            Map.entry("onam", festivalOnamItems("Onam")),
            Map.entry("vishu", festivalOnamItems("Vishu")),
            Map.entry("navratri", List.of(
                    new DemandItem("Fasting Flours (Sabudana / Kuttu)", "Staples", "Core fasting ingredients during Navratri", Set.of("sabudana", "kuttu", "singhara", "flour")),
                    new DemandItem("Milk, Curd & Ghee", "Dairy", "High demand for fasting meals and prasad", Set.of("milk", "curd", "dairy", "ghee")),
                    new DemandItem("Dry Fruits & Peanuts", "Dry Fruits", "Popular fasting snack and energy source", Set.of("dry fruit", "peanut", "groundnut", "almond")),
                    new DemandItem("Sweets & Sugar", "Sweets", "Used in offerings and festive desserts", Set.of("sweet", "sugar", "jaggery")))),
            Map.entry("ganesh", List.of(
                    new DemandItem("Jaggery & Coconut", "Puja & Staples", "Core ingredients for modak and prasad", Set.of("jaggery", "gur", "coconut")),
                    new DemandItem("Rice Flour & Ghee", "Grains & Dairy", "Essential for traditional modaks", Set.of("rice", "flour", "ghee")),
                    new DemandItem("Bananas & Sweets", "Puja & Sweets", "Used in daily aarti and prasad", Set.of("banana", "sweet", "ladoo")))),
            Map.entry("dussehra", festivalSweetSnackItems("Dussehra")),
            Map.entry("durga", festivalSweetSnackItems("Durga Puja")),
            Map.entry("rajyotsava", List.of(
                    new DemandItem("Sweets & Gift Packs", "Sweets", "High demand for Karnataka Rajyotsava celebrations", Set.of("sweet", "mithai", "gift")),
                    new DemandItem("Snacks & Namkeen", "Snacks", "Popular for community and office events", Set.of("snack", "namkeen", "mixture")),
                    new DemandItem("Cold Drinks & Juices", "Beverages", "Fast-moving refreshments for gatherings", Set.of("drink", "juice", "beverage")))),
            Map.entry("raksha bandhan", festivalRakhiItems()),
            Map.entry("rakhi", festivalRakhiItems()),
            Map.entry("shivaratri", List.of(
                    new DemandItem("Milk & Dairy", "Dairy", "Used for abhishekam and fasting beverages", Set.of("milk", "dairy", "curd", "ghee")),
                    new DemandItem("Bananas & Fruits", "Fruits", "Widely bought for fasting and offerings", Set.of("banana", "fruit", "apple")),
                    new DemandItem("Dry Fruits & Sugar", "Dry Fruits", "Popular fasting nutrition and prasad", Set.of("dry fruit", "sugar", "almond")))),
            Map.entry("janmashtami", List.of(
                    new DemandItem("Butter, Milk & Ghee", "Dairy", "Traditional offerings and festive sweets", Set.of("butter", "milk", "ghee", "dairy")),
                    new DemandItem("Sugar, Dry Fruits & Sweets", "Sweets", "Used for panjiri and prasad", Set.of("sugar", "dry fruit", "sweet", "makhana")))),
            Map.entry("lohri", festivalHarvestItems("Lohri")),
            Map.entry("baisakhi", festivalHarvestItems("Baisakhi")),
            Map.entry("chhath", List.of(
                    new DemandItem("Wheat Flour & Jaggery", "Staples", "Essential for thekua prasad", Set.of("wheat", "flour", "jaggery", "gur")),
                    new DemandItem("Bananas & Coconut", "Puja & Fruits", "Core offerings for Chhath Puja", Set.of("banana", "coconut")),
                    new DemandItem("Ghee & Dry Fruits", "Dairy & Dry Fruits", "Used in prasad preparation", Set.of("ghee", "dry fruit")))),
            Map.entry("karaga", festivalSweetSnackItems("Bengaluru Karaga")),
            Map.entry("dasara", festivalSweetSnackItems("Dasara")),
            Map.entry("varalakshmi", festivalHarvestItems("Varalakshmi Vratam")),
            Map.entry("bathukamma", festivalHarvestItems("Bathukamma")),
            Map.entry("bonalu", festivalHarvestItems("Bonalu")),
            Map.entry("bihu", festivalHarvestItems("Bihu")),
            Map.entry("rath yatra", festivalSweetSnackItems("Rath Yatra")),
            Map.entry("akshaya tritiya", festivalSweetSnackItems("Akshaya Tritiya")),
            Map.entry("vasant panchami", festivalSweetSnackItems("Vasant Panchami")),
            Map.entry("teej", festivalSweetSnackItems("Teej")),
            Map.entry("karwa chauth", festivalRakhiItems()));

    private static List<DemandItem> festivalDiwaliItems() {
        return List.of(
                new DemandItem("Sweets & Mithai Packs", "Sweets", "Peak festive gifting and celebration demand", Set.of("sweet", "mithai", "ladoo", "gift")),
                new DemandItem("Dry Fruits & Gift Boxes", "Dry Fruits", "Top corporate and family Diwali gift", Set.of("dry fruit", "almond", "cashew", "raisin", "gift")),
                new DemandItem("Snacks & Namkeen", "Snacks", "High demand for guests and family gatherings", Set.of("snack", "namkeen", "chakli", "mixture")),
                new DemandItem("Ghee & Cooking Oil", "Oils & Dairy", "Essential for home-made sweets and snacks", Set.of("ghee", "oil")),
                new DemandItem("Diyas, Candles & Puja Items", "Seasonal", "Core Diwali lighting and puja demand", Set.of("diya", "candle", "agarbatti", "incense", "camphor")),
                new DemandItem("Sugar, Rice & Flour", "Staples", "Used heavily for festive cooking", Set.of("sugar", "rice", "flour", "besan")));
    }

    private static List<DemandItem> festivalEidItems() {
        return List.of(
                new DemandItem("Vermicelli (Sevai / Sheer Khurma)", "Staples", "Core ingredient for traditional Eid desserts", Set.of("vermicelli", "sevai", "seviyan")),
                new DemandItem("Dates", "Dry Fruits", "Essential for Ramzan Iftar and Eid gifting", Set.of("date", "khajoor")),
                new DemandItem("Dry Fruits & Nuts", "Dry Fruits", "Used in sheer khurma, biryani, and gifting", Set.of("dry fruit", "almond", "cashew", "pistachio", "raisin")),
                new DemandItem("Basmati Rice & Spices", "Grains & Spices", "High demand for festive biryani and feasts", Set.of("basmati", "rice", "biryani", "spice", "garam masala")),
                new DemandItem("Milk, Ghee & Sugar", "Dairy & Staples", "Used in desserts and hospitality", Set.of("milk", "ghee", "sugar")));
    }

    private static List<DemandItem> festivalHarvestItems(String festival) {
        return List.of(
                new DemandItem("Sesame (Til) & Peanuts", "Staples", "Traditional " + festival + " festive ingredient", Set.of("sesame", "til", "peanut", "groundnut")),
                new DemandItem("Jaggery (Gur)", "Staples", "Essential for " + festival + " sweets and pongal", Set.of("jaggery", "gur", "bella")),
                new DemandItem("Rice & Lentils", "Grains", "Core cooking items for festive meals", Set.of("rice", "lentil", "dal", "moong")),
                new DemandItem("Milk & Ghee", "Dairy", "Used in traditional sweet dishes and offerings", Set.of("milk", "ghee", "dairy")),
                new DemandItem("Sugar & Dry Fruits", "Sweets", "High demand for festive sweets", Set.of("sugar", "dry fruit")));
    }

    private static List<DemandItem> festivalOnamItems(String festival) {
        return List.of(
                new DemandItem("Rice & Lentils", "Grains", "Core staples for the " + festival + " Sadya feast", Set.of("rice", "matta", "lentil", "dal")),
                new DemandItem("Coconut & Bananas", "Produce", "Essential for Sadya curries and chips", Set.of("coconut", "banana")),
                new DemandItem("Ghee, Jaggery & Spices", "Staples", "Used in payasam and festive dishes", Set.of("ghee", "jaggery", "gur", "spice")));
    }

    private static List<DemandItem> festivalRakhiItems() {
        return List.of(
                new DemandItem("Chocolates & Gift Packs", "Confectionery", "Top gifting choice alongside traditional sweets", Set.of("chocolate", "gift", "hamper")),
                new DemandItem("Sweets & Mithai", "Sweets", "Core traditional festive offering", Set.of("sweet", "mithai", "ladoo")),
                new DemandItem("Dry Fruits", "Dry Fruits", "Popular healthy festive gift", Set.of("dry fruit", "almond", "cashew")));
    }

    private static List<DemandItem> festivalSweetSnackItems(String festival) {
        return List.of(
                new DemandItem("Sweets & Mithai", "Sweets", "High celebration and gifting demand for " + festival, Set.of("sweet", "mithai", "ladoo")),
                new DemandItem("Snacks & Namkeen", "Snacks", "Served to guests during " + festival + " gatherings", Set.of("snack", "namkeen", "mixture")),
                new DemandItem("Ghee, Sugar & Dry Fruits", "Staples", "Used in festive cooking and offerings", Set.of("ghee", "sugar", "dry fruit", "flour")));
    }

    private FestivalProductMatcher() { }

    /** Returns festival-first recommended products independently of shop inventory. */
    static List<FestivalProductRecommendation> recommendedProducts(String eventName, List<Product> catalog) {
        String event = normalize(eventName);
        Map<String, DemandItem> matched = new LinkedHashMap<>();
        for (var entry : FESTIVAL_DEMAND) {
            if (event.contains(entry.getKey())) {
                for (DemandItem item : entry.getValue()) {
                    matched.putIfAbsent(item.name(), item);
                }
            }
        }
        List<FestivalProductRecommendation> results = new ArrayList<>();
        for (DemandItem item : matched.values()) {
            boolean inShop = catalog != null && catalog.stream()
                    .filter(Product::isActive)
                    .anyMatch(product -> matchesAnyTerm(product, item.matchTerms()));
            results.add(new FestivalProductRecommendation(item.name(), item.category(), item.reason(), inShop));
        }
        return results;
    }

    /** Returns IDs of existing active shop products that strictly match festival-relevant terms. */
    static List<Long> suggestions(String eventName, List<Product> catalog) {
        String event = normalize(eventName);
        Set<String> terms = FESTIVAL_DEMAND.stream()
                .filter(entry -> event.contains(entry.getKey()))
                .flatMap(entry -> entry.getValue().stream())
                .flatMap(item -> item.matchTerms().stream())
                .collect(Collectors.toSet());
        if (terms.isEmpty() || catalog == null) return List.of();
        return catalog.stream()
                .filter(Product::isActive)
                .filter(product -> matchesAnyTerm(product, terms))
                .map(Product::getId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .limit(20)
                .toList();
    }

    private static boolean matchesAnyTerm(Product product, Set<String> terms) {
        String searchable = normalize(product.getName() + " " + product.getCategory() + " " + product.getMarketCommodity());
        String padded = " " + searchable + " ";
        String[] tokens = searchable.split(" ");
        return terms.stream().anyMatch(term -> term.contains(" ")
                ? padded.contains(" " + term + " ")
                : Arrays.stream(tokens).anyMatch(token -> token.startsWith(term)));
    }

    static String normalize(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
}
