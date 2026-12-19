package com.smartstock.festival;

import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Product;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Imports source-dated national and state festival records into each shop calendar. */
@Component
public class IndianFestivalCalendarScheduler {
    private static final Logger log = LoggerFactory.getLogger(IndianFestivalCalendarScheduler.class);
    private static final String AUTO_SOURCE = "AUTO_SOURCE:api.dharun.dev";
    private static final Map<String, LocalDate> KARNATAKA_2027_HOLIDAYS = Map.ofEntries(
            Map.entry("makara sankranti", LocalDate.of(2027, 1, 15)),
            Map.entry("makar sankranti", LocalDate.of(2027, 1, 15)),
            Map.entry("uttarayana punya kala", LocalDate.of(2027, 1, 15)),
            Map.entry("republic day", LocalDate.of(2027, 1, 26)),
            Map.entry("maha shivaratri", LocalDate.of(2027, 3, 6)),
            Map.entry("maha shivratri", LocalDate.of(2027, 3, 6)),
            Map.entry("khutub e ramzan", LocalDate.of(2027, 3, 10)),
            Map.entry("good friday", LocalDate.of(2027, 3, 26)),
            Map.entry("ugadi", LocalDate.of(2027, 4, 7)),
            Map.entry("ugadi festival", LocalDate.of(2027, 4, 7)),
            Map.entry("dr b r ambedkar jayanthi", LocalDate.of(2027, 4, 14)),
            Map.entry("ambedkar jayanti", LocalDate.of(2027, 4, 14)),
            Map.entry("may day", LocalDate.of(2027, 5, 1)),
            Map.entry("labour day", LocalDate.of(2027, 5, 1)),
            Map.entry("bakrid", LocalDate.of(2027, 5, 17)),
            Map.entry("last day of moharram", LocalDate.of(2027, 6, 16)),
            Map.entry("last day of moharam", LocalDate.of(2027, 6, 16)),
            Map.entry("varasiddhi vinayaka vrata", LocalDate.of(2027, 9, 4)),
            Map.entry("mahalaya amavasye", LocalDate.of(2027, 9, 29)),
            Map.entry("gandhi jayanthi", LocalDate.of(2027, 10, 2)),
            Map.entry("gandhi jayanti", LocalDate.of(2027, 10, 2)),
            Map.entry("valmiki jayanthi", LocalDate.of(2027, 10, 15)),
            Map.entry("naraka chaturdashi", LocalDate.of(2027, 10, 28)),
            Map.entry("deepavali", LocalDate.of(2027, 10, 30)),
            Map.entry("diwali", LocalDate.of(2027, 10, 30)),
            Map.entry("kannada rajyosthava", LocalDate.of(2027, 11, 1)),
            Map.entry("kannada rajyotsava", LocalDate.of(2027, 11, 1)),
            Map.entry("kanakadasa jayanthi", LocalDate.of(2027, 11, 16)));
    private final ShopOwnerRepository owners;
    private final FestivalEventRepository events;
    private final ProductRepository products;
    private final RestClient source;

    public IndianFestivalCalendarScheduler(ShopOwnerRepository owners, FestivalEventRepository events,
            ProductRepository products,
            @Value("${smartstock.festivals.calendar-url:https://api.dharun.dev}") String baseUrl) {
        this.owners = owners;
        this.events = events;
        this.products = products;
        this.source = RestClient.builder().baseUrl(baseUrl)
                .requestFactory(com.smartstock.config.ExternalServiceHttp.boundedRequestFactory()).build();
    }

    @Scheduled(cron = "${smartstock.festivals.refresh-cron:0 20 2 * * *}", zone = "Asia/Kolkata")
    public void refreshCalendar() {
        int index = 0;
        Page<ShopOwner> page;
        do {
            page = owners.findAllWithShop(PageRequest.of(index++, 50));
            for (ShopOwner owner : page.getContent()) {
                if (owner.getShop() == null || owner.getShop().getId() == null) continue;
                try {
                    importForShop(owner);
                } catch (RuntimeException failure) {
                    log.warn("Festival calendar refresh failed for shop {}", owner.getShop().getId(), failure);
                }
            }
        } while (page.hasNext());
    }

    private void importForShop(ShopOwner owner) {
        String state = clean(owner.getShop().getState());
        if (state == null) log.info("Shop {} has no state configured; importing national festival entries only.",
                owner.getShop().getId());
        List<Product> shopProducts = products.findAllByShop_IdOrderByNameAsc(owner.getShop().getId()).stream()
                .filter(Product::isActive).toList();
        LocalDate today = LocalDate.now(zone(owner.getShop().getTimezone()));
        for (int year = today.getYear(); year <= today.getYear() + 1; year++) {
            final int targetYear = year;
            Map<String, Object> payload = source.get().uri(uri -> {
                var request = uri.path("/v1/festivals/{year}");
                return (state == null ? request : request.queryParam("state", state)).build(targetYear);
            }).retrieve().body(new org.springframework.core.ParameterizedTypeReference<>() { });
            if (payload == null || !(payload.get("data") instanceof List<?> rows)) {
                throw new IllegalStateException("Festival calendar provider returned an invalid response.");
            }
            importRows(owner, rows, state, shopProducts, today, targetYear);
        }
    }

    private void importRows(ShopOwner owner, List<?> rows, String state, List<Product> shopProducts,
            LocalDate today, int sourceYear) {
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> festival)) continue;
            String name = clean(text(festival.get("name")));
            LocalDate providerDate = festivalDate(festival, today);
            LocalDate date = karnatakaReferenceDate(name, providerDate, owner.getShop().getState(), sourceYear);
            if (date == null) date = providerDate;
            if (name == null || date == null || date.isBefore(today) || date.isAfter(today.plusDays(400))) continue;
            if (state == null && !"national".equalsIgnoreCase(text(festival.get("kind")))) continue;
            if (!stateMatches(festival.get("states"), state, text(festival.get("kind")))) continue;
            if (!localityMatches(festival, owner.getShop().getCity())) continue;
            Set<Long> linkedProducts = matchProducts(festival, shopProducts);
            String city = clean(owner.getShop().getCity());
            var existing = events.findFirstByShop_IdAndNameIgnoreCaseAndStartDate(owner.getShop().getId(), name, date);
            if (existing.isPresent()) {
                FestivalEvent event = existing.get();
                // A manually maintained event remains authoritative; only this importer's own records are refreshed.
                if (event.getNotes() == null || !event.getNotes().startsWith(AUTO_SOURCE)) continue;
                event.update(name, state, sourceLocality(festival, city), date, date, linkedProducts);
                events.save(event);
            } else {
                FestivalEvent event = new FestivalEvent(owner.getShop(), name, state,
                        sourceLocality(festival, city), date, date, linkedProducts);
                event.update(name, date, date, java.math.BigDecimal.ONE,
                        sourceNote(festival, providerDate, date, state) + " Verify for the shop locality and extend multi-day events. "
                                + "Products are mapped from tags and a small festival association list. 1.0x is neutral; "
                                + "demand uplift is used only when this shop's historical event sales support it.");
                events.save(event);
            }
        }
    }

    static LocalDate festivalDate(Map<?, ?> festival, LocalDate today) {
        List<LocalDate> sourceDates = new ArrayList<>();
        if (festival.get("date") instanceof String raw) {
            try { sourceDates.add(LocalDate.parse(raw)); } catch (RuntimeException ignored) { }
        }
        festival.forEach((key, value) -> {
            if (key instanceof String name && name.matches("date_\\d{4}") && value instanceof String raw) {
                try { sourceDates.add(LocalDate.parse(raw)); } catch (RuntimeException ignored) { }
            }
        });
        return sourceDates.stream().filter(date -> !date.isBefore(today)).min(LocalDate::compareTo).orElse(null);
    }

    static LocalDate karnatakaReferenceDate(String name, LocalDate providerDate, String shopState) {
        return karnatakaReferenceDate(name, providerDate, shopState,
                providerDate == null ? -1 : providerDate.getYear());
    }

    static LocalDate karnatakaReferenceDate(String name, LocalDate providerDate, String shopState, int sourceYear) {
        if (sourceYear != 2027 || shopState == null
                || !normalize(shopState).equals("karnataka")) return providerDate;
        return karnatakaHolidayName(name).map(KARNATAKA_2027_HOLIDAYS::get).orElse(providerDate);
    }

    private static java.util.Optional<String> karnatakaHolidayName(String name) {
        if (name == null) return java.util.Optional.empty();
        String normalizedName = normalize(name);
        return KARNATAKA_2027_HOLIDAYS.keySet().stream()
                .filter(key -> normalizedName.equals(key) || normalizedName.contains(key)).findFirst();
    }

    static boolean stateMatches(Object rawStates, String shopState) {
        return stateMatches(rawStates, shopState, null);
    }

    static boolean stateMatches(Object rawStates, String shopState, String kind) {
        if (rawStates == null) return "national".equalsIgnoreCase(kind);
        if (!(rawStates instanceof List<?> states)) return false;
        if (shopState == null || shopState.isBlank()) return states.stream()
                .anyMatch(value -> "all".equalsIgnoreCase(value.toString()));
        String normalizedShopState = normalize(shopState);
        return states.stream().anyMatch(value -> "all".equalsIgnoreCase(value.toString())
                || normalize(value.toString()).equals(normalizedShopState));
    }

    static boolean localityMatches(Map<?, ?> festival, String shopCity) {
        Object raw = festival.containsKey("localities") ? festival.get("localities")
                : festival.containsKey("districts") ? festival.get("districts") : festival.get("cities");
        if (raw == null) return true;
        if (shopCity == null || shopCity.isBlank() || !(raw instanceof List<?> localities)) return false;
        String city = normalize(shopCity);
        return localities.stream().anyMatch(value -> normalize(value.toString()).equals(city));
    }

    private static String sourceLocality(Map<?, ?> festival, String shopCity) {
        return festival.containsKey("localities") || festival.containsKey("districts") || festival.containsKey("cities")
                ? clean(shopCity) : null;
    }

    static String sourceNote(Map<?, ?> festival) {
        return sourceNote(festival, null, null, null);
    }

    static String sourceNote(Map<?, ?> festival, LocalDate providerDate, LocalDate resolvedDate, String state) {
        String note = AUTO_SOURCE + "; third-party panchang date; verify for the shop locality; source attribution: api.dharun.dev.";
        if (providerDate != null && resolvedDate != null && !providerDate.equals(resolvedDate)
                && isKarnataka(state) && resolvedDate.getYear() == 2027) {
            note += " Provider date " + providerDate + " differs from Karnataka DPAR 12 HHL 2026 (21 Nov 2026); "
                    + "using the notification date " + resolvedDate + " as the statewide reference.";
        } else if (resolvedDate != null && isKarnataka(state) && resolvedDate.getYear() == 2027
                && karnatakaHolidayName(text(festival.get("name"))).isPresent()) {
            note += " Statewide date checked against Karnataka DPAR 12 HHL 2026 (21 Nov 2026).";
        }
        String uncertainty = safe(text(festival.get("date_status"))) + " " + safe(text(festival.get("date_confidence")))
                + " " + safe(text(festival.get("uncertainty")));
        String name = normalize(safe(text(festival.get("name"))));
        if (uncertainty.matches("(?is).*\\b(expected|tentative|uncertain|unconfirmed|approximate)\\b.*")
                || name.contains("eid") || name.contains("ramzan") || name.contains("ramadan")
                || name.contains("bakrid") || name.contains("moharam") || name.contains("muharram")) {
            return note + " Date is tentative/uncertain and is not government-confirmed; owner confirmation required.";
        }
        return note;
    }

    private static boolean isKarnataka(String state) {
        return state != null && "karnataka".equals(normalize(state));
    }

    static Set<Long> matchProducts(Map<?, ?> festival, List<Product> products) {
        Set<String> hints = new LinkedHashSet<>();
        addHint(hints, festival.get("name"));
        if (festival.get("tags") instanceof List<?> tags) tags.forEach(tag -> addHint(hints, tag));
        if (festival.get("also_known_as") instanceof List<?> aliases) aliases.forEach(alias -> addHint(hints, alias));
        String festivalName = normalize(safe(text(festival.get("name"))));
        Map<String, List<String>> knownAssociations = Map.of(
                "diwali", List.of("diya", "candle", "lamp", "oil", "sweets", "dry fruit", "gift", "firework"),
                "deepavali", List.of("diya", "candle", "lamp", "oil", "sweets", "dry fruit", "gift"),
                "holi", List.of("gulal", "colour", "color", "pichkari", "water gun", "sweets"),
                "eid", List.of("dates", "vermicelli", "sewai", "semai", "meat", "sweets"),
                "pongal", List.of("rice", "jaggery", "sugarcane", "milk", "sesame"),
                "makar sankranti", List.of("sesame", "jaggery", "til", "kite", "sugarcane"),
                "ganesh", List.of("modak", "coconut", "flower", "sweets"),
                "navratri", List.of("flour", "fruit", "oil", "sweets", "garba"),
                "onam", List.of("banana", "rice", "flower", "vegetable"),
                "christmas", List.of("cake", "chocolate", "gift", "bread"));
        knownAssociations.forEach((event, words) -> {
            if (festivalName.contains(event)) words.forEach(word -> addHint(hints, word));
        });
        Set<Long> matches = new LinkedHashSet<>();
        for (Product product : products) {
            String searchable = normalize(String.join(" ", safe(product.getName()), safe(product.getCategory()),
                    safe(product.getMarketCommodity())));
            if (hints.stream().anyMatch(hint -> searchable.contains(hint) || hint.contains(searchable) && searchable.length() >= 4)) {
                matches.add(product.getId());
            }
        }
        return matches;
    }

    private static void addHint(Set<String> hints, Object raw) {
        if (raw == null) return;
        for (String token : normalize(raw.toString()).split(" ")) {
            if (token.length() >= 4) hints.add(token);
        }
    }

    private static String normalize(String value) {
        return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }
    private static String safe(String value) { return value == null ? "" : value; }
    private static String text(Object value) { return value == null ? null : value.toString(); }
    private static String clean(String value) { return value == null || value.isBlank() ? null : value.trim(); }
    private static java.time.ZoneId zone(String value) {
        try { return value == null || value.isBlank() ? java.time.ZoneId.of("Asia/Kolkata") : java.time.ZoneId.of(value); }
        catch (java.time.DateTimeException badZone) { return java.time.ZoneId.of("Asia/Kolkata"); }
    }
}
