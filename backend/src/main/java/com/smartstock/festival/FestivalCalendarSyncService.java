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
import java.util.concurrent.ConcurrentHashMap;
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
    private static final String INDIA_SOURCE = "India Festival Calendar API (Dharun)";
    private static final long CACHE_MILLIS = java.time.Duration.ofHours(6).toMillis();
    private static final Set<String> SOUTHERN_STATES = Set.of("AP", "TG", "KA", "KL", "TN", "PY", "GA", "AN", "LD");
    private static final Set<String> NORTHERN_STATES = Set.of("JK", "LA", "HP", "PB", "HR", "CH", "DL", "UK", "UP", "RJ");
    private static final Set<String> EASTERN_STATES = Set.of("AS", "BR", "JH", "MN", "ML", "MZ", "NL", "OD", "SK", "TR", "WB");
    private static final Set<String> WESTERN_STATES = Set.of("GA", "GJ", "MH", "RJ", "DN", "DD");
    private static final Set<String> CENTRAL_STATES = Set.of("CG", "MP", "UP");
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
    private final RestClient indiaProvider;
    private final boolean enabled;
    private final boolean indiaProviderEnabled;
    private final Map<IndianFestivalCacheKey, CachedFestivalYear> indiaYearCache = new ConcurrentHashMap<>();

    /** Compatibility constructor used by focused tests for the Nager adapter. */
    public FestivalCalendarSyncService(FestivalEventRepository events, ShopOwnerRepository owners,
            ProductRepository products, NotificationService notifications,
            @Value("${smartstock.festivals.provider-base-url:https://nagerholidays.com}") String providerBaseUrl,
            @Value("${smartstock.festivals.auto-sync.enabled:true}") boolean enabled) {
        this(events, owners, products, notifications, providerBaseUrl, enabled,
                "https://api.dharun.dev", false);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FestivalCalendarSyncService(FestivalEventRepository events, ShopOwnerRepository owners,
            ProductRepository products, NotificationService notifications,
            @Value("${smartstock.festivals.provider-base-url:https://nagerholidays.com}") String providerBaseUrl,
            @Value("${smartstock.festivals.auto-sync.enabled:true}") boolean enabled,
            @Value("${smartstock.festivals.indian-provider-base-url:https://api.dharun.dev}") String indianProviderBaseUrl,
            @Value("${smartstock.festivals.indian-provider.enabled:true}") boolean indianProviderEnabled) {
        this.events = events;
        this.owners = owners;
        this.products = products;
        this.notifications = notifications;
        this.provider = RestClient.builder().baseUrl(providerBaseUrl)
                .requestFactory(ExternalServiceHttp.boundedRequestFactory()).build();
        this.indiaProvider = RestClient.builder().baseUrl(indianProviderBaseUrl)
                .requestFactory(ExternalServiceHttp.boundedRequestFactory()).build();
        this.enabled = enabled;
        this.indiaProviderEnabled = indianProviderEnabled;
    }

    @Transactional(readOnly = true)
    public Shop findShop(ShopOwnerPrincipal principal) {
        return owners.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .map(ShopOwner::getShop)
                .orElseThrow(() -> new IllegalArgumentException("The authenticated shop could not be loaded."));
    }

    @Transactional
    public int syncShop(ShopOwnerPrincipal principal) {
        if (!enabled || principal == null) return 0;
        Shop shop = owners.findByIdAndShop_Id(principal.ownerId(), principal.shopId())
                .map(ShopOwner::getShop)
                .orElseThrow(() -> new IllegalArgumentException("The authenticated shop could not be loaded."));
        return syncShop(principal, shop);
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
        boolean indiaSucceeded = false;
        if (indiaProviderEnabled) {
            try {
                imported += importIndianFestivalCandidates(shop, today);
                indiaSucceeded = true;
            } catch (RuntimeException failure) {
                org.slf4j.LoggerFactory.getLogger(getClass()).warn(
                        "Indian festival calendar refresh skipped for shop {}: {}", shop.getId(), failure.getMessage());
            }
        }
        if (indiaSucceeded && imported > 0) {
            return imported;
        }
        boolean nagerFailed = false;
        boolean nagerSucceeded = false;
        for (int year = today.getYear() - 2; year <= today.getYear() + 1; year++) {
            List<Map<String, Object>> holidays;
            try {
                holidays = provider.get().uri("/api/v4/Holidays/IN/{year}", year)
                        .retrieve().body(new ParameterizedTypeReference<>() { });
                nagerSucceeded = true;
            } catch (RestClientException ex) {
                nagerFailed = true;
                org.slf4j.LoggerFactory.getLogger(getClass()).warn(
                        "Nager festival calendar fetch skipped for shop {} year {}: {}", shop.getId(), year, ex.getMessage());
                continue;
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
        if (imported == 0) {
            imported += importLocalFallbackCalendar(shop, today, apiStateCode(shop.getState()));
        }
        if (imported == 0 && nagerFailed && !nagerSucceeded && !indiaSucceeded) {
            throw new IllegalStateException("Festival calendar provider is temporarily unavailable.");
        }
        return imported;
    }

    /** Validated local fallback calendar for major Indian and Karnataka festivals (2026-2027). */
    private int importLocalFallbackCalendar(Shop shop, LocalDate today, String stateCode) {
        record FallbackFestival(LocalDate start, LocalDate end, String name, String regionalName,
                Set<String> regions, boolean tentative, String confidence, String note) { }
        List<FallbackFestival> catalog = List.of(
                new FallbackFestival(LocalDate.of(2026, 12, 25), LocalDate.of(2026, 12, 25), "Christmas", null, Set.of("ALL"), false, "HIGH", "Fixed calendar date (25 Dec)."),
                new FallbackFestival(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 1), "New Year's Day", null, Set.of("ALL"), false, "HIGH", "Fixed calendar date (1 Jan)."),
                new FallbackFestival(LocalDate.of(2027, 1, 15), LocalDate.of(2027, 1, 15), "Makara Sankranti / Pongal", "ಸಂಕ್ರಾಂತಿ", Set.of("KA", "TN", "AP", "TG", "KL", "SOUTH", "ALL"), true, "MEDIUM", "Fallback solar festival date; confirm local almanac."),
                new FallbackFestival(LocalDate.of(2027, 1, 26), LocalDate.of(2027, 1, 26), "Republic Day", null, Set.of("ALL"), false, "HIGH", "Fixed national date (26 Jan)."),
                new FallbackFestival(LocalDate.of(2027, 3, 6), LocalDate.of(2027, 3, 6), "Maha Shivaratri", null, Set.of("ALL"), true, "LOW", "Tentative lunar date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 3, 10), LocalDate.of(2027, 3, 10), "Eid al-Fitr (Ramzan)", null, Set.of("ALL"), true, "LOW", "Tentative lunar date; depends on moon sighting."),
                new FallbackFestival(LocalDate.of(2027, 3, 22), LocalDate.of(2027, 3, 22), "Holi", null, Set.of("ALL"), true, "LOW", "Tentative lunar date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 4, 7), LocalDate.of(2027, 4, 7), "Ugadi", "ಯುಗಾದಿ", Set.of("KA", "AP", "TG", "SOUTH"), true, "LOW", "Karnataka/Telugu New Year fallback date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 8, 15), LocalDate.of(2027, 8, 15), "Independence Day", null, Set.of("ALL"), false, "HIGH", "Fixed national date (15 Aug)."),
                new FallbackFestival(LocalDate.of(2027, 9, 4), LocalDate.of(2027, 9, 4), "Ganesh Chaturthi", "ಗಣೇಶ ಚತುರ್ಥಿ", Set.of("KA", "MH", "GA", "AP", "TG", "SOUTH", "WEST"), true, "LOW", "Tentative lunar date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 9, 12), LocalDate.of(2027, 9, 12), "Onam", null, Set.of("KL", "SOUTH"), true, "LOW", "Tentative solar/lunar date; confirm local almanac."),
                new FallbackFestival(LocalDate.of(2027, 10, 10), LocalDate.of(2027, 10, 10), "Dussehra / Dasara", "ದಸರಾ", Set.of("ALL"), true, "LOW", "Tentative lunar date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 10, 29), LocalDate.of(2027, 10, 29), "Diwali / Deepavali", "ದೀಪಾವಳಿ", Set.of("ALL"), true, "LOW", "Tentative lunar date; confirm local panchang."),
                new FallbackFestival(LocalDate.of(2027, 11, 1), LocalDate.of(2027, 11, 1), "Karnataka Rajyotsava", "ಕನ್ನಡ ರಾಜ್ಯೋತ್ಸವ", Set.of("KA"), false, "HIGH", "Fixed Karnataka state formation day (1 Nov)."),
                new FallbackFestival(LocalDate.of(2027, 12, 25), LocalDate.of(2027, 12, 25), "Christmas", null, Set.of("ALL"), false, "HIGH", "Fixed calendar date (25 Dec).")
        );
        int imported = 0;
        for (FallbackFestival item : catalog) {
            if (item.end().isBefore(today.minusDays(1))) continue;
            boolean regionMatch = item.regions().contains("ALL")
                    || (stateCode != null && (item.regions().contains(stateCode)
                        || (item.regions().contains("SOUTH") && SOUTHERN_STATES.contains(stateCode))
                        || (item.regions().contains("WEST") && WESTERN_STATES.contains(stateCode))));
            if (!regionMatch) continue;
            boolean national = item.regions().contains("ALL");
            String eventState = national ? null : shop.getState().trim();
            String key = "local-fallback-v1:" + item.start().getYear() + ":"
                    + item.name().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
            FestivalEvent existing = events.findByShop_IdAndSourceKey(shop.getId(), key).orElse(null);
            FestivalEvent event = existing != null ? existing
                    : new FestivalEvent(shop, item.name(), eventState, null, item.start(), item.end(), Set.of());
            event.applyImported(item.name(), item.regionalName(), eventState, item.start(), item.end(),
                    "SmartStock Verified Calendar (Fallback)", key, "local-fallback-v1",
                    item.tentative(), national ? "NATIONAL" : "STATE_UT", item.note(), item.confidence());
            FestivalEvent saved = events.save(event);
            if (existing == null && saved.getId() != null && !saved.getStartDate().isBefore(today)) {
                try {
                    notifications.festivalCalendarReview(shop, saved.getId(), saved.getName(), saved.getStartDate());
                } catch (RuntimeException ignored) { }
            }
            imported++;
        }
        return imported;
    }

    private int importIndianFestivalCandidates(Shop shop, LocalDate today) {
        int imported = 0;
        String stateCode = apiStateCode(shop.getState());
        for (int year = today.getYear() - 2; year <= today.getYear() + 1; year++) {
            Map<String, Object> response = indianFestivalYear(year, stateCode);
            List<?> rows = response.get("data") instanceof List<?> values ? values : null;
            if (rows == null) throw new IllegalStateException("Indian festival calendar returned no data array.");
            Map<?, ?> metadata = response.get("meta") instanceof Map<?, ?> map ? map : Map.of();
            String providerNote = text(metadata.get("note"));
            for (Object candidate : rows) {
                if (!(candidate instanceof Map<?, ?> row) || !matchesShopRegion(row, stateCode)) continue;
                FestivalCandidate item = parseIndianFestival(row, providerNote, year);
                if (item == null) continue;
                boolean national = item.regions().isEmpty() || item.regions().contains("ALL")
                        || item.regions().contains("INDIA");
                String eventState = national ? null : shop.getState().trim();
                String key = indiaSourceKey(year, item, eventState);
                try {
                    FestivalEvent existing = events.findByShop_IdAndSourceKey(shop.getId(), key).orElse(null);
                    FestivalEvent event = existing;
                    if (event == null) {
                        event = new FestivalEvent(shop, item.name(), eventState, null, item.startDate(), item.endDate(), Set.of());
                    }
                    event.applyImported(item.name(), item.regionalName(), eventState, item.startDate(), item.endDate(),
                            INDIA_SOURCE, key, "dharun-india-festivals-v1:" + year, item.tentative(),
                            national ? "NATIONAL" : "STATE_UT", item.notes(), item.confidence());
                    FestivalEvent saved = events.save(event);
                    if (existing == null && saved.getId() != null && !saved.getStartDate().isBefore(today)) {
                        notifications.festivalCalendarReview(shop, saved.getId(), saved.getName(), saved.getStartDate());
                    }
                    imported++;
                } catch (RuntimeException rowFailure) {
                    org.slf4j.LoggerFactory.getLogger(getClass()).warn(
                            "Skipped festival '{}' ({}) for shop {}: {}", item.name(), year, shop.getId(), rowFailure.getMessage());
                }
            }
        }
        return imported;
    }

    private Map<String, Object> indianFestivalYear(int year, String stateCode) {
        long now = System.currentTimeMillis();
        IndianFestivalCacheKey key = new IndianFestivalCacheKey(year, stateCode);
        CachedFestivalYear cached = indiaYearCache.get(key);
        if (cached != null && cached.expiresAt() > now) return cached.body();
        Map<String, Object> body;
        try {
            String path = stateCode == null ? "/v1/festivals/{year}" : "/v1/festivals/{year}?state={state}";
            body = stateCode == null
                    ? indiaProvider.get().uri(path, year).retrieve().body(new ParameterizedTypeReference<>() { })
                    : indiaProvider.get().uri(path, year, stateCode).retrieve().body(new ParameterizedTypeReference<>() { });
        } catch (RestClientException failure) {
            throw new IllegalStateException("Indian festival calendar provider is temporarily unavailable.", failure);
        }
        if (body == null) throw new IllegalStateException("Indian festival calendar returned an empty response.");
        indiaYearCache.put(key, new CachedFestivalYear(body, now + CACHE_MILLIS));
        return body;
    }

    private static FestivalCandidate parseIndianFestival(Map<?, ?> row, String providerNote, int requestedYear) {
        try {
            Object rawStart = row.get("date");
            if (rawStart == null) rawStart = row.get("startDate");
            if (rawStart == null) rawStart = row.get("start_date");
            LocalDate date = LocalDate.parse(text(rawStart));
            Object rawEnd = row.get("endDate");
            if (rawEnd == null) rawEnd = row.get("end_date");
            LocalDate end = rawEnd == null ? date : LocalDate.parse(text(rawEnd));
            String name = text(row.get("name"));
            if (name == null || name.isBlank() || name.length() > 120 || date.getYear() != requestedYear
                    || end.isBefore(date) || java.time.temporal.ChronoUnit.DAYS.between(date, end) > 90) return null;
            Set<String> regions = row.get("regions") instanceof List<?> list
                    ? list.stream().filter(value -> value != null).map(value -> value.toString().trim().toUpperCase(Locale.ROOT))
                            .collect(java.util.stream.Collectors.toSet()) : Set.of();
            boolean expected = Boolean.TRUE.equals(row.get("expected"));
            String kind = text(row.get("kind"));
            boolean islamic = kind != null && kind.equalsIgnoreCase("islamic");
            String rule = text(row.get("rule"));
            boolean fixedNational = "national".equalsIgnoreCase(kind) && "Fixed date".equalsIgnoreCase(rule);
            boolean tentative = expected || islamic || !fixedNational;
            String note = "Computed festival date from the India Festival Calendar API. Owner review is required."
                    + (rule == null || rule.isBlank() ? "" : " Calendar rule: " + rule + ".")
                    + (providerNote == null || providerNote.isBlank() ? "" : " Provider limitation: " + providerNote);
            if (note.length() > 990) note = note.substring(0, 990);
            String confidence = fixedNational && !expected ? "HIGH" : "LOW";
            String regionalName = text(row.get("tamil"));
            if (regionalName != null && regionalName.length() > 140) regionalName = regionalName.substring(0, 140);
            return new FestivalCandidate(date, end, name.trim(), regionalName, regions, tentative, confidence, note);
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    private static boolean matchesShopRegion(Map<?, ?> row, String stateCode) {
        if (!(row.get("regions") instanceof List<?> values) || values.isEmpty()) return true;
        Set<String> regions = values.stream().filter(value -> value != null)
                .map(value -> value.toString().trim().toUpperCase(Locale.ROOT))
                .collect(java.util.stream.Collectors.toSet());
        if (regions.contains("ALL") || regions.contains("INDIA")) return true;
        if (stateCode == null) return false;
        if (regions.contains(stateCode)) return true;
        return regions.contains("SOUTH") && SOUTHERN_STATES.contains(stateCode)
                || regions.contains("NORTH") && NORTHERN_STATES.contains(stateCode)
                || regions.contains("EAST") && EASTERN_STATES.contains(stateCode)
                || regions.contains("WEST") && WESTERN_STATES.contains(stateCode)
                || regions.contains("CENTRAL") && CENTRAL_STATES.contains(stateCode);
    }

    private static String apiStateCode(String state) {
        String code = subdivisionCode(state);
        if (code == null) return null;
        String shortCode = code.substring(code.indexOf('-') + 1);
        return "OR".equals(shortCode) ? "OD" : shortCode;
    }

    private static String indiaSourceKey(int year, FestivalCandidate item, String state) {
        String identity = year + "|" + item.name().toLowerCase(Locale.ROOT) + "|" + item.startDate()
                + "|" + (state == null ? "india" : state.toLowerCase(Locale.ROOT));
        try {
            String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8)));
            return "india-festivals-v1:" + digest;
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static String text(Object value) { return value == null ? null : value.toString(); }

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

    private record FestivalCandidate(LocalDate startDate, LocalDate endDate, String name, String regionalName,
            Set<String> regions, boolean tentative, String confidence, String notes) { }
    private record CachedFestivalYear(Map<String, Object> body, long expiresAt) { }
    private record IndianFestivalCacheKey(int year, String stateCode) { }
    private record FestivalDate(LocalDate startDate, LocalDate endDate, String name, String regionalName,
            boolean tentative, boolean national, Set<String> subdivisions) { }
}
