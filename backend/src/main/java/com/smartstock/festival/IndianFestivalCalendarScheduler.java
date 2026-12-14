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
            importRows(owner, rows, state, shopProducts, today);
        }
    }

    private void importRows(ShopOwner owner, List<?> rows, String state, List<Product> shopProducts, LocalDate today) {
        for (Object row : rows) {
            if (!(row instanceof Map<?, ?> festival)) continue;
            String name = clean(text(festival.get("name")));
            LocalDate date = festivalDate(festival, today);
            if (name == null || date == null || date.isBefore(today) || date.isAfter(today.plusDays(400))) continue;
            if (state == null && !"national".equalsIgnoreCase(text(festival.get("kind")))) continue;
            if (!stateMatches(festival.get("states"), state)) continue;
            Set<Long> linkedProducts = matchProducts(festival, shopProducts);
            String city = clean(owner.getShop().getCity());
            var existing = events.findFirstByShop_IdAndNameIgnoreCaseAndStartDate(owner.getShop().getId(), name, date);
            if (existing.isPresent()) {
                FestivalEvent event = existing.get();
                // A manually maintained event remains authoritative; only this importer's own records are refreshed.
                if (event.getNotes() == null || !event.getNotes().startsWith(AUTO_SOURCE)) continue;
                event.update(name, state, city, date, date, linkedProducts);
                events.save(event);
            } else {
                FestivalEvent event = new FestivalEvent(owner.getShop(), name, state, city, date, date, linkedProducts);
                event.update(name, date, date, java.math.BigDecimal.ONE,
                        AUTO_SOURCE + "; third-party panchang date; verify for the shop locality and extend multi-day events. "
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

    private static boolean stateMatches(Object rawStates, String shopState) {
        if (shopState == null || rawStates == null) return true;
        if (!(rawStates instanceof List<?> states)) return true;
        return states.stream().anyMatch(value -> "all".equalsIgnoreCase(value.toString())
                || normalize(value.toString()).equals(normalize(shopState)));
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
