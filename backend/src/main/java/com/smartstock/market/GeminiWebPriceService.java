package com.smartstock.market;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.ExternalServiceHttp;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Uses Gemini with the google_search grounding tool to look up current web prices
 * for a shop's inventory products and return explicit source citations.
 * Never fabricates prices when unconfigured, unavailable, or lacking citations.
 */
@Service
public class GeminiWebPriceService {
    private static final Logger log = LoggerFactory.getLogger(GeminiWebPriceService.class);
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern JSON_BLOCK = Pattern.compile("```(?:json)?\\s*(\\{.*?})\\s*```", Pattern.DOTALL);

    private final ProductRepository products;
    private final ShopOwnerRepository owners;
    private final MarketPriceRepository marketPrices;
    private final String apiKey;
    private final String model;
    private final RestClient client;
    private final AtomicInteger consecutiveQuotaFailures = new AtomicInteger(0);
    private final AtomicReference<Instant> circuitOpenUntil = new AtomicReference<>(Instant.EPOCH);
    private static final int CIRCUIT_BREAKER_THRESHOLD = 2;
    private static final long MAX_BACKOFF_SECONDS = 600L;
    public static final String GEMINI_SOURCE = "Gemini Web Search";
    private static final ZoneId INDIA_ZONE = ZoneId.of("Asia/Kolkata");

    public GeminiWebPriceService(
            ProductRepository products,
            ShopOwnerRepository owners,
            String apiKey,
            String model,
            String baseUrl) {
        this(products, owners, null, apiKey, model, baseUrl);
    }

    @Autowired
    public GeminiWebPriceService(
            ProductRepository products,
            ShopOwnerRepository owners,
            @Autowired(required = false) MarketPriceRepository marketPrices,
            @Value("${smartstock.market.gemini-api-key:}") String apiKey,
            @Value("${smartstock.market.gemini-model:gemini-2.5-flash}") String model,
            @Value("${smartstock.market.gemini-base-url:https://generativelanguage.googleapis.com}") String baseUrl) {
        this.products = products;
        this.owners = owners;
        this.marketPrices = marketPrices;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = (model == null || model.isBlank()) ? "gemini-2.5-flash" : model.trim();
        this.client = RestClient.builder()
                .baseUrl((baseUrl == null || baseUrl.isBlank())
                        ? "https://generativelanguage.googleapis.com"
                        : baseUrl.trim())
                .requestFactory(ExternalServiceHttp.agmarknetRequestFactory())
                .build();
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    @Transactional
    public WebPriceResponse lookupProductPrice(ShopOwnerPrincipal owner, Long productId) {
        Product product = products.findByShop_IdAndId(owner.shopId(), productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found for this shop."));
        Shop shop = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId())
                .map(ShopOwner::getShop)
                .orElse(null);
        String location = buildLocation(shop);
        if (!isConfigured()) {
            return cachedOrUnavailable(shop, product, "UNCONFIGURED",
                    "GEMINI_API_KEY is not configured on the backend service.");
        }
        WebPriceResponse response = queryGemini(product, location);
        if ("VERIFIED_WEB_SOURCE".equals(response.verificationStatus()) && response.price() != null
                && response.price().signum() > 0) {
            persistVerifiedObservation(shop, product, response);
            return response;
        }
        if (response.price() == null) {
            return cachedOrUnavailable(shop, product, response.verificationStatus(), response.notes());
        }
        return response;
    }

    private void persistVerifiedObservation(Shop shop, Product product, WebPriceResponse response) {
        if (marketPrices == null || shop == null) return;
        try {
            String commodity = (product.getMarketCommodity() != null && !product.getMarketCommodity().isBlank())
                    ? product.getMarketCommodity().trim() : product.getName().trim();
            String marketArea = (shop.getMarketArea() != null && !shop.getMarketArea().isBlank())
                    ? shop.getMarketArea().trim()
                    : (shop.getCity() != null && !shop.getCity().isBlank() ? shop.getCity().trim() : "India");
            String marketName = (response.sourceName() != null && !response.sourceName().isBlank())
                    ? truncate(response.sourceName().trim(), 150) : "Web source";
            String unit = (response.unit() != null && !response.unit().isBlank())
                    ? truncate(response.unit().trim(), 32) : product.getUnit();
            LocalDate obsDate = parseDateOrToday(response.observedDate());
            String currency = (response.currency() != null && !response.currency().isBlank())
                    ? response.currency().trim().toUpperCase(java.util.Locale.ROOT) : "INR";
            String priceDef = "WEB_SEARCH_VERIFIED";
            if (marketPrices.existsEquivalentObservation(shop.getId(), commodity, marketArea, marketName,
                    obsDate, GEMINI_SOURCE, unit, currency, priceDef)) {
                return;
            }
            MarketPrice entity = new MarketPrice(shop, truncate(commodity, 150), truncate(marketArea, 120),
                    marketName, response.price(), unit, obsDate, GEMINI_SOURCE, response.retrievedAt());
            entity.enrichDetails(null, null, null, null, "RETAIL_WEB", null,
                    response.packSize() == null ? null : truncate(response.packSize().trim(), 64));
            String citationUrl = response.citations().isEmpty() ? null
                    : truncate(response.citations().getFirst().url(), 200);
            entity.recordSourceDetails(citationUrl, priceDef, shop.getState(), currency);
            marketPrices.save(entity);
        } catch (RuntimeException ex) {
            log.warn("Could not persist Gemini verified web price for product {}: {}", product.getId(), ex.getMessage());
        }
    }

    private WebPriceResponse cachedOrUnavailable(Shop shop, Product product, String status, String reason) {
        if (marketPrices != null && shop != null) {
            try {
                String commodity = (product.getMarketCommodity() != null && !product.getMarketCommodity().isBlank())
                        ? product.getMarketCommodity().trim() : product.getName().trim();
                List<MarketPrice> rows = marketPrices.findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(
                        shop.getId(), commodity);
                MarketPrice cached = rows.stream()
                        .filter(row -> GEMINI_SOURCE.equalsIgnoreCase(row.getSource()))
                        .max(Comparator.comparing(MarketPrice::getPriceDate)
                                .thenComparing(MarketPrice::getSourceTimestamp))
                        .orElse(null);
                if (cached != null && cached.getPrice() != null && cached.getPrice().signum() > 0) {
                    List<Citation> citations = (cached.getSourceRecordId() != null
                            && (cached.getSourceRecordId().startsWith("https://")
                                || cached.getSourceRecordId().startsWith("http://")))
                            ? List.of(new Citation(cached.getMarketName(), cached.getSourceRecordId()))
                            : List.of();
                    return new WebPriceResponse(
                            product.getId(),
                            product.getName(),
                            product.getName(),
                            cached.getPackSize(),
                            cached.getPrice(),
                            cached.getCurrency() == null ? "INR" : cached.getCurrency(),
                            cached.getUnit(),
                            "RETAIL_ONLINE",
                            cached.getMarketName(),
                            cached.getPriceDate().toString(),
                            cached.getSourceTimestamp(),
                            "CACHED_WEB_SOURCE",
                            "CACHED",
                            "Showing previously saved web price (cached). Live refresh status: " + reason,
                            citations);
                }
            } catch (RuntimeException ex) {
                log.warn("Cached Gemini web price lookup failed for product {}: {}", product.getId(), ex.getMessage());
            }
        }
        return unavailable(product, status, reason);
    }

    private static LocalDate parseDateOrToday(String value) {
        if (value != null && !value.isBlank()) {
            try { return LocalDate.parse(value.trim()); } catch (RuntimeException ignored) { }
        }
        return LocalDate.now(INDIA_ZONE);
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() <= max ? value : value.substring(0, max);
    }

    private WebPriceResponse queryGemini(Product product, String location) {
        Instant openUntil = circuitOpenUntil.get();
        Instant now = Instant.now();
        if (openUntil.isAfter(now)) {
            long waitSeconds = Math.max(1L, Duration.between(now, openUntil).getSeconds());
            return unavailable(product, "CIRCUIT_OPEN",
                    "Gemini is temporarily paused after repeated quota/rate-limit errors. Retry in " + waitSeconds + "s. Other market price sources remain available.");
        }
        String prompt = buildPrompt(product, location);
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", prompt)))),
                "tools", List.of(Map.of("google_search", Map.of())),
                "generationConfig", Map.of(
                        "temperature", 0.1,
                        "maxOutputTokens", 512));

        String rawResponse = null;
        List<String> modelsToTry = new ArrayList<>();
        modelsToTry.add(model);
        for (String fallback : List.of("gemini-2.5-flash", "gemini-2.0-flash", "gemini-flash-latest")) {
            if (!modelsToTry.contains(fallback)) {
                modelsToTry.add(fallback);
            }
        }
        int lastCode = 0;
        String lastSanitizedError = null;
        for (String candidateModel : modelsToTry) {
            try {
                rawResponse = client.post()
                        .uri("/v1beta/models/{model}:generateContent", candidateModel)
                        .header("x-goog-api-key", apiKey)
                        .header("Content-Type", "application/json")
                        .body(body)
                        .retrieve()
                        .body(String.class);
                consecutiveQuotaFailures.set(0);
                circuitOpenUntil.set(Instant.EPOCH);
                if (!candidateModel.equals(model)) {
                    log.info("Gemini web price lookup succeeded using fallback model {} (configured model was {})", candidateModel, model);
                }
                break;
            } catch (RestClientResponseException ex) {
                lastCode = ex.getStatusCode().value();
                lastSanitizedError = sanitizeErrorBody(ex.getResponseBodyAsString());
                log.warn("Gemini web price lookup failed: model={} status={} product={} detail={}",
                        candidateModel, lastCode, product.getId(), lastSanitizedError);
                if (lastCode == 404) {
                    continue;
                }
                if (lastCode == 400) {
                    return unavailable(product, "BAD_REQUEST",
                            "Gemini API rejected the request format (HTTP 400). Verify GEMINI_MODEL and tool configuration.");
                }
                if (lastCode == 401 || lastCode == 403) {
                    return unavailable(product, "AUTH_FAILED",
                            "Gemini API rejected access (HTTP " + lastCode + "). Check GEMINI_API_KEY and billing/quota.");
                }
                if (lastCode == 429) {
                    String retryAfter = ex.getResponseHeaders() == null
                            ? null : ex.getResponseHeaders().getFirst("Retry-After");
                    long backoffSeconds = recordQuotaFailureAndComputeBackoff(retryAfter);
                    return unavailable(product, "RATE_LIMITED",
                            "Gemini API rate limit reached (HTTP 429). Retry after " + backoffSeconds
                                    + "s. Other market price sources remain available.");
                }
                return unavailable(product, "UNAVAILABLE",
                        "Gemini web price service returned HTTP " + lastCode + ".");
            } catch (RestClientException ex) {
                log.warn("Gemini web price lookup unreachable: model={} product={} error={}",
                        candidateModel, product.getId(), ex.getClass().getSimpleName());
                return unavailable(product, "UNAVAILABLE",
                        "Gemini web price service is temporarily unreachable or timed out.");
            }
        }
        if (rawResponse == null) {
            return unavailable(product, "MODEL_NOT_FOUND",
                    "Configured Gemini model returned HTTP " + lastCode
                            + (lastSanitizedError == null || lastSanitizedError.isBlank() ? "." : ": " + lastSanitizedError));
        }

        return parseResponse(product, rawResponse);
    }

    private long recordQuotaFailureAndComputeBackoff(String retryAfterHeader) {
        int failures = consecutiveQuotaFailures.incrementAndGet();
        Long parsedRetryAfter = parseRetryAfterSeconds(retryAfterHeader);
        long baseBackoff = Math.min(MAX_BACKOFF_SECONDS, 30L << Math.min(4, Math.max(0, failures - 1)));
        long jitter = ThreadLocalRandom.current().nextLong(0, 10);
        long backoff = parsedRetryAfter != null ? Math.min(MAX_BACKOFF_SECONDS, Math.max(1L, parsedRetryAfter)) : baseBackoff + jitter;
        if (failures >= CIRCUIT_BREAKER_THRESHOLD || parsedRetryAfter != null) {
            circuitOpenUntil.set(Instant.now().plusSeconds(backoff));
        }
        return backoff;
    }

    private static Long parseRetryAfterSeconds(String header) {
        if (header == null || header.isBlank()) return null;
        try {
            return Long.parseLong(header.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static String sanitizeErrorBody(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonNode err = MAPPER.readTree(body).path("error");
            String msg = err.path("message").asText("").trim();
            if (!msg.isEmpty()) {
                String redacted = msg.replaceAll("AIza[0-9A-Za-z_-]{10,}", "[REDACTED]");
                return redacted.substring(0, Math.min(200, redacted.length()));
            }
        } catch (Exception ignored) { }
        String compact = body.replaceAll("\\s+", " ").replaceAll("AIza[0-9A-Za-z_-]{10,}", "[REDACTED]").trim();
        return compact.substring(0, Math.min(200, compact.length()));
    }

    WebPriceResponse parseResponse(Product product, String rawResponse) {
        Instant retrievedAt = Instant.now();
        if (rawResponse == null || rawResponse.isBlank()) {
            return unavailable(product, "UNAVAILABLE", "Gemini returned an empty response.");
        }
        try {
            JsonNode root = MAPPER.readTree(rawResponse);
            JsonNode candidate = root.path("candidates").path(0);
            if (candidate.isMissingNode()) {
                return unavailable(product, "UNAVAILABLE", "Gemini returned no candidates.");
            }

            String text = extractText(candidate);
            List<Citation> citations = extractCitations(candidate);
            JsonNode parsed = extractJsonObject(text);

            String matchedName = textOrNull(parsed, "productName");
            String packSize = textOrNull(parsed, "packSize");
            BigDecimal price = decimalOrNull(parsed, "price");
            String currency = defaultText(textOrNull(parsed, "currency"), "INR");
            String unit = defaultText(textOrNull(parsed, "unit"), product.getUnit());
            String priceType = defaultText(textOrNull(parsed, "priceType"), "UNKNOWN");
            String sourceName = textOrNull(parsed, "sourceName");
            String observedDate = textOrNull(parsed, "observedDate");
            String notes = textOrNull(parsed, "notes");

            String status;
            String freshnessStatus;
            if (price == null || price.signum() <= 0) {
                status = "UNAVAILABLE";
                freshnessStatus = "UNAVAILABLE";
                if (notes == null) {
                    notes = "No current web price found with sufficient certainty.";
                }
            } else if (!citations.isEmpty()) {
                status = "VERIFIED_WEB_SOURCE";
                freshnessStatus = "RECENT";
            } else {
                status = "ESTIMATE_UNVERIFIED";
                freshnessStatus = "ESTIMATE_UNVERIFIED";
            }

            return new WebPriceResponse(
                    product.getId(),
                    product.getName(),
                    matchedName == null ? product.getName() : matchedName,
                    packSize,
                    price,
                    currency,
                    unit,
                    priceType,
                    sourceName,
                    observedDate,
                    retrievedAt,
                    status,
                    freshnessStatus,
                    notes,
                    citations);
        } catch (Exception ex) {
            log.warn("Failed to parse Gemini web price response for product {}: {}", product.getId(), ex.getMessage());
            return unavailable(product, "UNAVAILABLE", "Could not parse the web price response.");
        }
    }

    private static String buildPrompt(Product product, String location) {
        String category = product.getCategory() == null ? "" : " (category: " + product.getCategory() + ")";
        String commodity = product.getMarketCommodity() == null ? "" : " (commodity: " + product.getMarketCommodity() + ")";
        return "Use Google Search to find the latest available Indian market/retail price for this grocery product: "
                + product.getName() + category + commodity
                + ", unit: " + product.getUnit()
                + (location.isBlank() ? ", India." : ", near " + location + ", India.")
                + "\nRespond ONLY with a single JSON object (no extra prose) using these exact keys:\n"
                + "{\n"
                + "  \"productName\": \"exact matched product name\",\n"
                + "  \"packSize\": \"pack size or weight, e.g. 1 kg or 500 g\",\n"
                + "  \"price\": numeric value in INR or null if not found,\n"
                + "  \"currency\": \"INR\",\n"
                + "  \"unit\": \"kg/L/pack/etc.\",\n"
                + "  \"priceType\": \"RETAIL_ONLINE | WHOLESALE_MANDI | MRP | UNKNOWN\",\n"
                + "  \"sourceName\": \"store or market site name\",\n"
                + "  \"observedDate\": \"YYYY-MM-DD if stated on source else null\",\n"
                + "  \"notes\": \"brief note or reason if unavailable\"\n"
                + "}\n"
                + "If you cannot find a real current price from search results, set price to null.";
    }

    private static String buildLocation(Shop shop) {
        if (shop == null) return "";
        List<String> parts = new ArrayList<>();
        if (shop.getMarketArea() != null && !shop.getMarketArea().isBlank()) parts.add(shop.getMarketArea().trim());
        if (shop.getCity() != null && !shop.getCity().isBlank()) parts.add(shop.getCity().trim());
        if (shop.getState() != null && !shop.getState().isBlank()) parts.add(shop.getState().trim());
        return String.join(", ", parts);
    }

    private static String extractText(JsonNode candidate) {
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : candidate.path("content").path("parts")) {
            if (part.hasNonNull("text")) {
                sb.append(part.get("text").asText());
            }
        }
        return sb.toString().trim();
    }

    private static List<Citation> extractCitations(JsonNode candidate) {
        Map<String, Citation> dedup = new LinkedHashMap<>();
        JsonNode chunks = candidate.path("groundingMetadata").path("groundingChunks");
        if (chunks.isArray()) {
            for (JsonNode chunk : chunks) {
                JsonNode web = chunk.path("web");
                String uri = web.path("uri").asText("").trim();
                String title = web.path("title").asText("").trim();
                if (!uri.isEmpty() && (uri.startsWith("https://") || uri.startsWith("http://"))) {
                    dedup.putIfAbsent(uri, new Citation(title.isEmpty() ? uri : title, uri));
                }
            }
        }
        return new ArrayList<>(dedup.values());
    }

    private static JsonNode extractJsonObject(String text) {
        if (text == null || text.isBlank()) return MAPPER.createObjectNode();
        try {
            return MAPPER.readTree(text);
        } catch (Exception ignored) {
            Matcher matcher = JSON_BLOCK.matcher(text);
            if (matcher.find()) {
                try { return MAPPER.readTree(matcher.group(1)); } catch (Exception ignored2) { }
            }
            int start = text.indexOf('{');
            int end = text.lastIndexOf('}');
            if (start >= 0 && end > start) {
                try { return MAPPER.readTree(text.substring(start, end + 1)); } catch (Exception ignored3) { }
            }
            return MAPPER.createObjectNode();
        }
    }

    private static String textOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) return null;
        String text = value.asText("").trim();
        return text.isEmpty() ? null : text;
    }

    private static String defaultText(String value, String fallback) {
        return value == null ? fallback : value;
    }

    private static BigDecimal decimalOrNull(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (value.isMissingNode() || value.isNull()) return null;
        if (value.isNumber()) return value.decimalValue();
        try {
            String cleaned = value.asText("").replaceAll("[^0-9.]", "");
            return cleaned.isEmpty() ? null : new BigDecimal(cleaned);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private static WebPriceResponse unavailable(Product product, String status, String notes) {
        return new WebPriceResponse(
                product.getId(),
                product.getName(),
                null,
                null,
                null,
                "INR",
                product.getUnit(),
                "UNKNOWN",
                null,
                null,
                Instant.now(),
                status,
                "UNAVAILABLE",
                notes,
                List.of());
    }

    public record Citation(String title, String url) { }

    public record WebPriceResponse(
            Long productId,
            String productName,
            String matchedProductName,
            String packSize,
            BigDecimal price,
            String currency,
            String unit,
            String priceType,
            String sourceName,
            String observedDate,
            Instant retrievedAt,
            String verificationStatus,
            String freshnessStatus,
            String notes,
            List<Citation> citations) { }
}
