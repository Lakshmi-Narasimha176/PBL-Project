package com.smartstock.festival;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class FestivalProductMatcherTest {
    @Test
    void proposesRelevantProductsWithoutActivatingForecastAssociations() {
        Shop shop = new Shop("Shop", "Address");
        Product rice = new Product(shop, "Sona Masoori Rice", "RICE", "Grains", "kg",
                BigDecimal.TEN, BigDecimal.valueOf(12), BigDecimal.ONE);
        Product priceTag = new Product(shop, "Price label", "TAG", "Office", "piece",
                BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO);
        ReflectionTestUtils.setField(rice, "id", 11L);
        ReflectionTestUtils.setField(priceTag, "id", 12L);

        assertEquals(List.of(11L), FestivalProductMatcher.suggestions("Diwali", List.of(rice, priceTag)));
        assertEquals(List.of(), FestivalProductMatcher.suggestions("Republic Day", List.of(rice, priceTag)));
    }
}
