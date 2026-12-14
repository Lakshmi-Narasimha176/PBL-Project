package com.smartstock.festival;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class IndianFestivalCalendarSchedulerTest {
    @Test
    void importsOnlySourceDatedOccurrencesThatAreStillUpcoming() {
        Map<String, Object> event = Map.of("date_2026", "2026-01-01", "date_2027", "2027-01-01");
        assertEquals(LocalDate.of(2027, 1, 1), IndianFestivalCalendarScheduler.festivalDate(event,
                LocalDate.of(2026, 12, 14)));
        assertEquals(LocalDate.of(2027, 1, 6), IndianFestivalCalendarScheduler.festivalDate(
                Map.of("date", "2027-01-06", "name", "Festival"), LocalDate.of(2026, 12, 14)));
        assertNull(IndianFestivalCalendarScheduler.festivalDate(Map.of("month", 1, "day", 1),
                LocalDate.of(2026, 12, 14)));
    }

    @Test
    void linksOnlyProductsWithFestivalTagOrKnownFestivalAssociation() {
        Shop shop = new Shop("Shop", "Address");
        Product diya = new Product(shop, "Clay diya", "D1", "Festival supplies", "each",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
        Product rice = new Product(shop, "Rice", "R1", "Groceries", "kg",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
        Product soap = new Product(shop, "Soap", "S1", "Personal care", "each",
                BigDecimal.ONE, BigDecimal.TEN, BigDecimal.ZERO);
        ReflectionTestUtils.setField(diya, "id", 1L);
        ReflectionTestUtils.setField(rice, "id", 2L);
        ReflectionTestUtils.setField(soap, "id", 3L);
        assertEquals(java.util.Set.of(1L), IndianFestivalCalendarScheduler.matchProducts(
                Map.of("name", "Diwali", "tags", List.of("lights", "diyas")), List.of(diya, rice, soap)));
    }
}
