package com.smartstock.festival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FestivalProductMatcherTest {
    @Test
    void newYearRecommendsCelebrationItemsIndependentlyAndExcludesUnrelatedVegetables() {
        Shop shop = new Shop("Local Kirana", "Bengaluru");
        Product onion = new Product(shop, "Onion", "ONI-1", "Vegetable", "kg",
                new BigDecimal("25.00"), new BigDecimal("40.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(onion, "id", 1L);
        Product chilli = new Product(shop, "Green Chilli", "CHL-1", "Vegetable", "kg",
                new BigDecimal("40.00"), new BigDecimal("60.00"), new BigDecimal("2.00"));
        ReflectionTestUtils.setField(chilli, "id", 2L);

        List<Long> matchedIds = FestivalProductMatcher.suggestions("New Year's Day", List.of(onion, chilli));
        assertTrue(matchedIds.isEmpty(), "New Year must not match unrelated vegetables like Onion or Green Chilli");

        List<FestivalProductMatcher.FestivalProductRecommendation> recs =
                FestivalProductMatcher.recommendedProducts("New Year's Day", List.of(onion, chilli));
        assertFalse(recs.isEmpty());
        assertTrue(recs.stream().anyMatch(r -> r.name().contains("Cakes") && !r.inShop()));
        assertTrue(recs.stream().anyMatch(r -> r.name().contains("Chocolates") && !r.inShop()));
        assertTrue(recs.stream().anyMatch(r -> r.name().contains("Cold Drinks") && !r.inShop()));
        assertTrue(recs.stream().noneMatch(r -> r.name().toLowerCase().contains("onion") || r.name().toLowerCase().contains("chilli")));
    }

    @Test
    void marksStockedFestivalItemsAsInShop() {
        Shop shop = new Shop("Local Kirana", "Bengaluru");
        Product gulal = new Product(shop, "Herbal Gulal", "GUL-1", "Seasonal", "pack",
                new BigDecimal("20.00"), new BigDecimal("40.00"), new BigDecimal("10.00"));
        ReflectionTestUtils.setField(gulal, "id", 5L);

        List<FestivalProductMatcher.FestivalProductRecommendation> recs =
                FestivalProductMatcher.recommendedProducts("Holi", List.of(gulal));
        assertTrue(recs.stream().anyMatch(r -> r.name().contains("Colours") && r.inShop()));
        assertEquals(List.of(5L), FestivalProductMatcher.suggestions("Holi", List.of(gulal)));
    }
}
