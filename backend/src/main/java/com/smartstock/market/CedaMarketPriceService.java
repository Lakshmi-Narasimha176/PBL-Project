package com.smartstock.market;

import com.smartstock.config.ExternalServiceHttp;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.Shop;
import com.smartstock.repositories.MarketPriceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** Server-side adapter for the documented CEDA Agri Market Data API. */
@Service
public class CedaMarketPriceService {
    public static final String SOURCE_NAME = "CEDA Agri Market Data (AGMARKNET)";
    private final MarketPriceRepository prices;
    private final String token;
    private final int lookbackDays;
    private final RestClient client;

    public CedaMarketPriceService(MarketPriceRepository prices,
            @Value("${smartstock.market.ceda-api-token:}") String token,
            @Value("${smartstock.market.ceda-base-url:https://api.ceda.ashoka.edu.in/v1}") String baseUrl,
            @Value("${smartstock.market.ceda-lookback-days:30}") int lookbackDays) {
        this.prices = prices;
        this.token = token == null ? "" : token.trim();
        this.lookbackDays = Math.max(1, Math.min(90, lookbackDays));
        this.client = RestClient.builder()
                .baseUrl(baseUrl == null || baseUrl.isBlank() ? "https://api.ceda.ashoka.edu.in/v1" : baseUrl.trim())
                .defaultHeader("Authorization", "Bearer " + this.token)
                .requestFactory(ExternalServiceHttp.boundedRequestFactory())
                .build();
    }

    public boolean configured() { return !token.isBlank(); }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public SyncResult sync(Shop shop, List<String> commodities) {
        if (!configured()) return new SyncResult(false, false, 0, 0, null, "CEDA_API_TOKEN is not configured.");
        if (shop.getState() == null || shop.getCity() == null || shop.getState().isBlank() || shop.getCity().isBlank()) {
            return new SyncResult(true, false, 0, 0, null, "Shop state and city are required for CEDA market lookup.");
        }
        try {
            Map<String, Object> commodityBody = get("/agmarknet/commodities");
            Map<String, Object> geographyBody = get("/agmarknet/geographies");
            List<?> providerCommodities = list(data(commodityBody, "commodities"));
            List<?> geographies = list(data(geographyBody, "geographies"));
            if (providerCommodities == null || geographies == null) {
                throw new IllegalStateException("CEDA returned an invalid commodity or geography response.");
            }
            Map<?, ?> state = geographies.stream().filter(Map.class::isInstance).map(Map.class::cast)
                    .filter(row -> normalized(text(first(row, "state_name", "census_state_name"))).equals(normalized(shop.getState())))
                    .findFirst().orElse(null);
            if (state == null) return new SyncResult(true, false, 0, 0, null, "CEDA has no exact match for the shop state.");
            List<?> districts = list(state.get("districts"));
            if (districts == null) districts = geographies.stream().filter(Map.class::isInstance).map(Map.class::cast)
                    .filter(row -> sameValue(first(row, "state_id", "census_state_id"), first(state, "state_id", "census_state_id")))
                    .toList();
            List<?> districtMatches = districts == null ? List.of() : districts.stream().filter(Map.class::isInstance).map(Map.class::cast)
                    .filter(row -> sameDistrict(text(first(row, "district_name", "census_district_name")), shop.getCity()))
                    .toList();
            if (districtMatches.size() > 1) {
                List<?> urbanMatches = districtMatches.stream()
                        .filter(row -> row instanceof Map<?, ?> map
                                && normalized(text(first(map, "district_name", "census_district_name"))).contains("urban"))
                        .toList();
                if (urbanMatches.size() == 1) districtMatches = urbanMatches;
            }
            if (districtMatches.size() != 1) return new SyncResult(true, false, 0, 0, null, "CEDA has no unambiguous district match for the shop city.");
            Map<?, ?> district = (Map<?, ?>) districtMatches.getFirst();

            int imported = 0;
            int invalid = 0;
            int matched = 0;
            LocalDate latestDate = null;
            for (String name : commodities.stream().filter(value -> value != null && !value.isBlank()).distinct().limit(12).toList()) {
                Map<?, ?> commodity = providerCommodities.stream().filter(Map.class::isInstance).map(Map.class::cast)
                        .filter(row -> normalized(text(first(row, "name", "commodity_name"))).equals(normalized(name)))
                        .findFirst().orElse(null);
                if (commodity == null) continue;
                matched++;
                Integer commodityId = integer(first(commodity, "id", "commodity_id"));
                Integer stateId = integer(first(state, "state_id", "census_state_id"));
                Integer districtId = integer(first(district, "district_id", "census_district_id"));
                Map<String, Object> request = Map.of(
                        "commodity_id", commodityId,
                        "state_id", stateId,
                        "district_id", List.of(districtId),
                        "from_date", LocalDate.now().minusDays(lookbackDays).toString(),
                        "to_date", LocalDate.now().toString());
                Map<String, Object> response = client.post().uri("/agmarknet/prices").body(request).retrieve()
                        .body(new ParameterizedTypeReference<>() { });
                List<?> rows = response == null ? null : list(data(response, "data"));
                if (rows == null) throw new IllegalStateException("CEDA price response did not contain a data array.");
                for (Object item : rows) {
                    if (!(item instanceof Map<?, ?> row)) { invalid++; continue; }
                    try {
                        LocalDate date = sourceDate(row.get("date"));
                        BigDecimal price = decimal(row.get("modal_price"));
                        if (price == null || price.signum() <= 0 || date.isAfter(LocalDate.now().plusDays(1))
                                || date.isBefore(LocalDate.now().minusDays(lookbackDays))
                                || mismatched(row.get("commodity_id"), commodityId)
                                || mismatched(row.get("census_state_id"), stateId)
                                || mismatched(row.get("census_district_id"), districtId)) {
                            invalid++;
                            continue;
                        }
                        if (latestDate == null || date.isAfter(latestDate)) latestDate = date;
                        String marketId = text(row.get("market_id"));
                        String market = marketId == null ? "CEDA district aggregate" : "CEDA market " + marketId;
                        String marketArea = text(first(district, "district_name", "census_district_name"));
                        if (prices.existsEquivalentObservation(shop.getId(), name, marketArea, market, date,
                                SOURCE_NAME, "quintal", "INR", "COMMODITY")) continue;
                        MarketPrice observation = new MarketPrice(shop, name, text(district.get("district_name")), market,
                                price, "quintal", date, SOURCE_NAME, Instant.now());
                        observation.enrichDetails(nonnegativeDecimal(row.get("min_price")), nonnegativeDecimal(row.get("max_price")),
                                null, null, "COMMODITY", null, null);
                        observation.recordSourceDetails(sourceRecordId(row, state, district, commodity, date),
                                "AGMARKNET_MODAL_PRICE", text(first(state, "state_name", "census_state_name")), "INR");
                        MarketPriceNormalizer.Result normalized = MarketPriceNormalizer.normalize(price, "quintal");
                        if (normalized != null) {
                            observation.recordNormalization(normalized.price(), normalized.unit(), normalized.factor(),
                                    MarketPriceNormalizer.RULE_VERSION);
                        }
                        prices.save(observation);
                        imported++;
                    } catch (RuntimeException malformed) { invalid++; }
                }
            }
            if (matched == 0) return new SyncResult(true, false, 0, 0, null, "CEDA has no exact match for the requested commodities.");
            return new SyncResult(true, true, imported, invalid, latestDate,
                    "Imported " + imported + " dated prices; rejected " + invalid + " invalid rows.");
        } catch (RestClientResponseException failure) {
            int status = failure.getStatusCode().value();
            String guidance = status == 401 || status == 403 ? " Check CEDA_API_TOKEN." : " Check the CEDA provider status.";
            throw new IllegalStateException("CEDA market request failed (HTTP " + status + ")." + guidance);
        } catch (org.springframework.web.client.RestClientException failure) {
            throw new IllegalStateException("CEDA market service is temporarily unavailable.");
        }
    }

    private Map<String, Object> get(String path) {
        Map<String, Object> body = client.get().uri(path).retrieve().body(new ParameterizedTypeReference<>() { });
        return body == null ? Map.of() : body;
    }

    private static List<?> list(Object value) { return value instanceof List<?> rows ? rows : null; }
    private static Object data(Map<String, Object> body, String legacyKey) {
        Object output = body.get("output");
        if (output instanceof Map<?, ?> wrapped && wrapped.containsKey("data")) return wrapped.get("data");
        return body.get(legacyKey);
    }
    private static Object first(Map<?, ?> row, String preferred, String fallback) {
        Object value = row.get(preferred);
        return value == null ? row.get(fallback) : value;
    }
    private static boolean sameValue(Object left, Object right) {
        return left != null && right != null && left.toString().equals(right.toString());
    }
    private static String text(Object value) { return value == null ? null : value.toString(); }
    private static LocalDate sourceDate(Object value) {
        String raw = text(value);
        if (raw == null) throw new IllegalArgumentException("Missing source date.");
        try { return LocalDate.parse(raw); }
        catch (java.time.format.DateTimeParseException ignored) {
            return LocalDate.parse(raw, java.time.format.DateTimeFormatter.ofPattern("M/d/uuuu", Locale.US));
        }
    }
    private static Integer integer(Object value) { return value instanceof Number n ? n.intValue() : Integer.valueOf(value.toString()); }
    private static boolean mismatched(Object value, Integer expected) { return value != null && !integer(value).equals(expected); }
    private static BigDecimal decimal(Object value) {
        if (value == null || value.toString().isBlank()) return null;
        try { return new BigDecimal(value.toString()); } catch (NumberFormatException ignored) { return null; }
    }
    private static BigDecimal nonnegativeDecimal(Object value) {
        BigDecimal parsed = decimal(value);
        return parsed != null && parsed.signum() >= 0 ? parsed : null;
    }
    private static String sourceRecordId(Map<?, ?> row, Map<?, ?> state, Map<?, ?> district,
            Map<?, ?> commodity, LocalDate date) {
        String marketId = text(row.get("market_id"));
        if (marketId != null && !marketId.isBlank()) return "ceda:" + marketId + ":" + date;
        String identity = String.join("|", text(first(state, "state_name", "census_state_name")),
                text(first(district, "district_name", "census_district_name")),
                text(first(commodity, "name", "commodity_name")), String.valueOf(row.get("market_name")), date.toString());
        try {
            byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "ceda:" + java.util.HexFormat.of().formatHex(digest);
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }
    private static String normalized(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }
    private static String canonicalDistrict(String value) {
        String n = normalized(value).replace("urban", "").replace("rural", "");
        return switch (n) {
            case "bengaluru", "bangalore" -> "bengaluru";
            case "mysuru", "mysore" -> "mysuru";
            case "mangaluru", "mangalore" -> "mangaluru";
            case "belagavi", "belgaum" -> "belagavi";
            case "kalaburagi", "gulbarga" -> "kalaburagi";
            case "ballari", "bellary" -> "ballari";
            case "shivamogga", "shimoga" -> "shivamogga";
            case "hubballi", "hubli", "hubballidharwad", "hublidharwad" -> "hubballidharwad";
            case "mumbai", "bombay" -> "mumbai";
            case "kolkata", "calcutta" -> "kolkata";
            case "chennai", "madras" -> "chennai";
            default -> n;
        };
    }
    private static boolean sameDistrict(String district, String city) {
        String d = canonicalDistrict(district);
        String c = canonicalDistrict(city);
        return !d.isEmpty() && d.equals(c);
    }

    public record SyncResult(boolean configured, boolean complete, int imported, int rejected, LocalDate latestSourceDate, String detail) { }
}
