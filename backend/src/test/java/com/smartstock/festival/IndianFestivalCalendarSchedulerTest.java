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

    @Test
    void filtersStateAndExplicitLocalityWithoutGuessingShopLocalObservances() {
        assertEquals(true, IndianFestivalCalendarScheduler.stateMatches(List.of("Karnataka"), "Karnataka"));
        assertEquals(false, IndianFestivalCalendarScheduler.stateMatches(List.of("Kerala"), "Karnataka"));
        assertEquals(false, IndianFestivalCalendarScheduler.stateMatches(List.of("Karnataka"), null));
        assertEquals(false, IndianFestivalCalendarScheduler.stateMatches(null, "Karnataka"));
        assertEquals(false, IndianFestivalCalendarScheduler.stateMatches(null, "Karnataka", "state"));
        assertEquals(true, IndianFestivalCalendarScheduler.stateMatches(null, "Karnataka", "national"));
        assertEquals(true, IndianFestivalCalendarScheduler.localityMatches(Map.of("name", "Ugadi"), "Mysuru"));
        assertEquals(true, IndianFestivalCalendarScheduler.localityMatches(
                Map.of("districts", List.of("Kodagu")), "Kodagu"));
        assertEquals(false, IndianFestivalCalendarScheduler.localityMatches(
                Map.of("districts", List.of("Kodagu")), "Bengaluru"));
        assertEquals(false, IndianFestivalCalendarScheduler.localityMatches(
                Map.of("cities", List.of("Mysuru")), null));
    }

    @Test
    void preservesUncertainDateAndProviderAttributionForOwnerReview() {
        String uncertain = IndianFestivalCalendarScheduler.sourceNote(Map.of(
                "name", "Eid al-Fitr", "date_status", "expected"));
        org.junit.jupiter.api.Assertions.assertTrue(uncertain.contains("tentative/uncertain"));
        org.junit.jupiter.api.Assertions.assertTrue(uncertain.contains("not government-confirmed"));
        org.junit.jupiter.api.Assertions.assertTrue(uncertain.contains("api.dharun.dev"));
        String ordinary = IndianFestivalCalendarScheduler.sourceNote(Map.of("name", "Ugadi"));
        org.junit.jupiter.api.Assertions.assertFalse(ordinary.contains("not government-confirmed"));
        org.junit.jupiter.api.Assertions.assertTrue(ordinary.contains("verify for the shop locality"));
    }

    @Test
    void usesKarnatakaStatewide2027NotificationAsDateReferenceWithoutConfirmingMoveableDates() {
        Map<String, LocalDate> holidays = Map.ofEntries(
                Map.entry("Makara Sankranti", LocalDate.of(2027, 1, 15)),
                Map.entry("Republic Day", LocalDate.of(2027, 1, 26)),
                Map.entry("Maha Shivaratri", LocalDate.of(2027, 3, 6)),
                Map.entry("Khutub-E-Ramzan", LocalDate.of(2027, 3, 10)),
                Map.entry("Good Friday", LocalDate.of(2027, 3, 26)),
                Map.entry("Ugadi Festival", LocalDate.of(2027, 4, 7)),
                Map.entry("Dr. B.R. Ambedkar Jayanthi", LocalDate.of(2027, 4, 14)),
                Map.entry("May Day (Labour Day)", LocalDate.of(2027, 5, 1)),
                Map.entry("Bakrid", LocalDate.of(2027, 5, 17)),
                Map.entry("Last Day of Moharam", LocalDate.of(2027, 6, 16)),
                Map.entry("Varasiddhi Vinayaka Vrata", LocalDate.of(2027, 9, 4)),
                Map.entry("Mahalaya Amavasye", LocalDate.of(2027, 9, 29)),
                Map.entry("Gandhi Jayanthi", LocalDate.of(2027, 10, 2)),
                Map.entry("Valmiki Jayanthi", LocalDate.of(2027, 10, 15)),
                Map.entry("Naraka Chaturdashi", LocalDate.of(2027, 10, 28)),
                Map.entry("Deepavali", LocalDate.of(2027, 10, 30)),
                Map.entry("Kannada Rajyosthava", LocalDate.of(2027, 11, 1)),
                Map.entry("Kanakadasa Jayanthi", LocalDate.of(2027, 11, 16)));
        holidays.forEach((name, date) -> assertEquals(date, IndianFestivalCalendarScheduler.karnatakaReferenceDate(
                name, date.plusDays(1), "Karnataka"), name));
        assertEquals(LocalDate.of(2027, 4, 7), IndianFestivalCalendarScheduler.karnatakaReferenceDate(
                "Ugadi", null, "Karnataka", 2027));
        assertNull(IndianFestivalCalendarScheduler.karnatakaReferenceDate("Ugadi", null, "Karnataka", 2028));

        LocalDate providerUgadi = LocalDate.of(2027, 4, 8);
        LocalDate officialUgadi = LocalDate.of(2027, 4, 7);
        assertEquals(officialUgadi, IndianFestivalCalendarScheduler.karnatakaReferenceDate(
                "Ugadi Festival", providerUgadi, "Karnataka"));
        assertEquals(providerUgadi, IndianFestivalCalendarScheduler.karnatakaReferenceDate(
                "Ugadi Festival", providerUgadi, "Kerala"));
        assertEquals(LocalDate.of(2027, 10, 30), IndianFestivalCalendarScheduler.karnatakaReferenceDate(
                "Diwali", LocalDate.of(2027, 11, 1), "Karnataka"));
        String discrepancy = IndianFestivalCalendarScheduler.sourceNote(Map.of("name", "Ugadi"),
                providerUgadi, officialUgadi, "Karnataka");
        org.junit.jupiter.api.Assertions.assertTrue(discrepancy.contains("Provider date 2027-04-08 differs"));
        org.junit.jupiter.api.Assertions.assertTrue(discrepancy.contains("using the notification date 2027-04-07"));
        String moveable = IndianFestivalCalendarScheduler.sourceNote(Map.of("name", "Bakrid"),
                LocalDate.of(2027, 5, 17), LocalDate.of(2027, 5, 17), "Karnataka");
        org.junit.jupiter.api.Assertions.assertTrue(moveable.contains("tentative/uncertain"));
        org.junit.jupiter.api.Assertions.assertTrue(moveable.contains("Statewide date checked against Karnataka DPAR"));
    }
}
