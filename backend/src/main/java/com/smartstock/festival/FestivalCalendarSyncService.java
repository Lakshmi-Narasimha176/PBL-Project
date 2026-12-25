package com.smartstock.festival;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.ExternalServiceHttp;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Imports national and shop-state public dates; unreviewed events have no product forecast effect. */
@Service
public class FestivalCalendarSyncService {
    private static final String SOURCE = "Nager.Date";
    private static final Map<String, String> STATE_CODES = Map.ofEntries(
            Map.entry("andhra pradesh", "IN-AP"), Map.entry("arunachal pradesh", "IN-AR"),
            Map.entry("assam", "IN-AS"), Map.entry("bihar", "IN-BR"),
            Map.entry("chhattisgarh", "IN-CG"), Map.entry("goa", "IN-GA"),
            Map.entry("gujarat", "IN-GJ"), Map.entry("haryana", "IN-HR"),
            Map.entry("himachal pradesh", "IN-HP"), Map.entry("jharkhand", "IN-JH"),
            Map.entry("karnataka", "IN-KA"), Map.entry("kerala", "IN-KL"),
            Map.entry("madhya pradesh", "IN-MP"), Map.entry("maharashtra", "IN-MH"),
            Map.entry("manipur", "IN-MN"), Map.entry("meghalaya", "IN-ML"),
            Map.entry("mizoram", "IN-MZ"), Map.entry("nagaland", "IN-NL"),
            Map.entry("odisha", "IN-OR"), Map.entry("orissa", "IN-OR"),
            Map.entry("punjab", "IN-PB"), Map.entry("rajasthan", "IN-RJ"),
            Map.entry("sikkim", "IN-SK"), Map.entry("tamil nadu", "IN-TN"),
            Map.entry("telangana", "IN-TG"), Map.entry("tripura", "IN-TR"),
            Map.entry("uttar pradesh", "IN-UP"), Map.entry("uttarakhand", "IN-UK"),
            Map.entry("west bengal", "IN-WB"), Map.entry("andaman and nicobar islands", "IN-AN"),
            Map.entry("chandigarh", "IN-CH"), Map.entry("delhi", "IN-DL"),
            Map.entry("jammu and kashmir", "IN-JK"), Map.entry("ladakh", "IN-LA"),
            Map.entry("lakshadweep", "IN-LD"), Map.entry("puducherry", "IN-PY"));

    private final FestivalEventRepository events;
    private final ShopOwnerRepository owners;
    private final NotificationService notifications;
    private final ProductRepository products;
    private final RestClient provider;
    private final boolean enabled;

    public FestivalCalendarSyncService(FestivalEventRepository events, ShopOwnerRepository owners,
            ProductRepository products, NotificationService notifications,
            @Value("${smartstock.festivals.provider-base-url:https://nagerholidays.com}") String providerBaseUrl,
            @Value("${smartstock.festivals.auto-sync.enabled:true}") boolean enabled) {
        this.events = events;
        this.owners = owners;
        this.products = products;
        this.notifications = notifications;
        this.provider = RestClient.builder().baseUrl(providerBaseUrl)
                .requestFactory(ExternalServiceHttp.boundedRequestFactory()).build();
        this.enabled = enabled;
    }

    @Transactional(readOnly = true)
    public Shop findShop(ShopOwnerPrincipal principal) {
        return owners.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .map(ShopOwner::getShop)
                .orElseThrow(() -> new IllegalArgumentException("The authenticated shop could not be loaded."));
    }

    @Transactional
    public int syncShop(ShopOwnerPrincipal principal, Shop shop) {
        if (!enabled || principal == null || shop == null || shop.getId() == null) return 0;
        String subdivision = subdivisionCode(shop.getState());
        ZoneId zone;
        try { zone = ZoneId.of(shop.getTimezone()); }
        catch (RuntimeException invalidZone) { zone = ZoneId.of("Asia/Kolkata"); }
        LocalDate today = LocalDate.now(zone);
        int imported = 0;
        for (int year = today.getYear() - 2; year <= today.getYear() + 1; year++) {
            List<Map<String, Object>> holidays;
            try {
                holidays = provider.get().uri("/api/v4/Holidays/IN/{year}", year)
                        .retrieve().body(new ParameterizedTypeReference<>() { });
            } catch (RestClientException ex) {
                throw new IllegalStateException("Festival calendar provider is temporarily unavailable.", ex);
            }
            if (holidays == null) continue;
            for (Map<String, Object> holiday : holidays) {
                FestivalDate item = parse(holiday);
                if (item == null || item.startDate().getYear() != year || !isPublicHoliday(holiday)
                        || !(item.national() || subdivision != null && item.subdivisions().contains(subdivision))) continue;
                String regionalState = item.national() ? null : shop.getState().trim();
                String key = sourceKey(year, item.name(), regionalState);
                FestivalEvent existing = events.findByShop_IdAndSourceKey(shop.getId(), key).orElse(null);
                if (existing == null) {
                    FestivalEvent event = new FestivalEvent(shop, item.name(), regionalState, null,
                            item.startDate(), item.endDate(), Set.of());
                    event.applyImported(item.name(), item.regionalName(), regionalState, item.startDate(), item.endDate(),
                            SOURCE, key, "nager-date-v4:" + year, item.tentative(), item.national() ? "NATIONAL" : "STATE_UT",
                            "Provider dates are calendar candidates; this source does not resolve city-level observance differences.");
                    FestivalEvent saved = events.save(event);
                    if (saved.getId() != null && !saved.getStartDate().isBefore(today)) {
                        notifications.festivalCalendarReview(shop, saved.getId(), saved.getName(), saved.getStartDate());
                    }
                } else {
                    existing.applyImported(item.name(), item.regionalName(), regionalState, item.startDate(), item.endDate(),
                            SOURCE, key, "nager-date-v4:" + year, item.tentative(), item.national() ? "NATIONAL" : "STATE_UT",
                            "Provider dates are calendar candidates; this source does not resolve city-level observance differences.");
                    events.save(existing);
                }
                imported++;
            }
        }
        return imported;
    }

    @Transactional
    public void syncAllShops() {
        if (!enabled) return;
        for (ShopOwner owner : owners.findAll()) {
            Shop shop = owner.getShop();
            if (shop == null || shop.getId() == null) continue;
            try { syncShop(new ShopOwnerPrincipal(owner.getId(), shop.getId()), shop); }
            catch (Exception ex) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn(
                        "Festival calendar refresh skipped for shop {}: {}", shop.getId(), ex.getMessage());
            }
        }
    }

    private static FestivalDate parse(Map<String, Object> holiday) {
        try {
            Object rawDate = holiday.getOrDefault("startDate", holiday.getOrDefault("start_date", holiday.get("date")));
            if (rawDate == null || holiday.get("name") == null) return null;
            LocalDate date = LocalDate.parse(rawDate.toString());
            Object rawEnd = holiday.getOrDefault("endDate", holiday.getOrDefault("end_date", rawDate));
            LocalDate endDate = LocalDate.parse(rawEnd.toString());
            if (endDate.isBefore(date)) return null;
            String name = holiday.get("name").toString().trim();
            if (name.isEmpty()) return null;
            if (name.length() > 120) name = name.substring(0, 120);
            String regionalName = holiday.get("localName") == null ? null : holiday.get("localName").toString().trim();
            Object values = holiday.get("subdivisionCodes");
            Set<String> subdivisions = values instanceof List<?> list
                    ? list.stream().filter(value -> value != null)
                            .map(value -> value.toString().toUpperCase(Locale.ROOT))
                            .collect(java.util.stream.Collectors.toSet())
                    : Set.of();
            boolean tentative = name.matches("(?i).*\\b(eid|ramzan|ramadan|muharram|milad|bakrid|bakra eid)\\b.*");
            return new FestivalDate(date, endDate, name, regionalName, tentative,
                    Boolean.TRUE.equals(holiday.get("nationalHoliday")), subdivisions);
        } catch (RuntimeException invalid) { return null; }
    }

    private static boolean isPublicHoliday(Map<String, Object> holiday) {
        Object value = holiday.get("holidayTypes");
        if (!(value instanceof List<?> types) || types.isEmpty()) return true;
        return types.stream().filter(type -> type != null)
                .anyMatch(type -> "PUBLIC".equalsIgnoreCase(type.toString()));
    }

    private static String subdivisionCode(String state) {
        if (state == null || state.isBlank()) return null;
        String normalized = state.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        return normalized.matches("in-[a-z]{2}") ? normalized.toUpperCase(Locale.ROOT) : STATE_CODES.get(normalized);
    }

    private static String sourceKey(int year, String name, String state) {
        try {
            String identity = (state == null ? "IN" : state.toLowerCase(Locale.ROOT)) + "|" + name.toLowerCase(Locale.ROOT);
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8)));
            return "nager-v4:IN:" + year + ":" + digest;
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private record FestivalDate(LocalDate startDate, LocalDate endDate, String name, String regionalName,
            boolean tentative, boolean national, Set<String> subdivisions) { }
}
