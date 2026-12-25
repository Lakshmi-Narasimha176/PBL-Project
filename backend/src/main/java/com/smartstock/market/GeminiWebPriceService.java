package com.smartstock.market;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.ExternalServiceHttp;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
    private final String apiKey;
    private final String model;
    private final RestClient client;

    @Autowired
    public GeminiWebPriceService(
            ProductRepository products,
            ShopOwnerRepository owners,
            @Value("${smartstock.market.gemini-api-key:}") String apiKey,
            @Value("${smartstock.market.gemini-model:gemini-2.5-flash}") String model,
            @Value("${smartstock.market.gemini-base-url:https://generativelanguage.googleapis.com}") String baseUrl) {
        this.products = products;
        this.owners = owners;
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

    @Transactional(readOnly = true)
    public WebPriceResponse lookupProductPrice(ShopOwnerPrincipal owner, Long productId) {
        Product product = products.findByShop_IdAndId(owner.shopId(), productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found for this shop."));
        Shop shop = owners.findByIdAndShop_Id(owner.ownerId(), owner.shopId())
                .map(ShopOwner::getShop)
                .orElse(null);
        String location = buildLocation(shop);
        if (!isConfigured()) {
            return unavailable(product, "UNCONFIGURED",
                    "GEMINI_API_KEY is not configured on the backend service.");
        }
        return queryGemini(product, location);
    }

    private WebPriceResponse queryGemini(Product product, String location) {
        String prompt = buildPrompt(product, location);
        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", prompt)))),
                "tools", List.of(Map.of("google_search", Map.of())),
                "generationConfig", Map.of(
                        "temperature", 0.1,
                        "maxOutputTokens", 512));

        String rawResponse;
        try {
            rawResponse = client.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .header("Content-Type", "application/json")
                    .body(body)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException ex) {
            int code = ex.getStatusCode().value();
            log.warn("Gemini web price lookup failed with HTTP {} for product {}", code, product.getId());
            if (code == 401 || code == 403) {
                return unavailable(product, "AUTH_FAILED",
                        "Gemini API rejected the request (HTTP " + code + "). Check GEMINI_API_KEY.");
            }
            if (code == 429) {
                return unavailable(product, "RATE_LIMITED",
                        "Gemini API rate limit reached. Retry shortly.");
            }
            return unavailable(product, "UNAVAILABLE",
                    "Gemini web price service returned HTTP " + code + ".");
        } catch (RestClientException ex) {
            log.warn("Gemini web price lookup unreachable for product {}: {}", product.getId(), ex.getMessage());
            return unavailable(product, "UNAVAILABLE",
                    "Gemini web price service is temporarily unreachable or timed out.");
        }

        return parseResponse(product, rawResponse);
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
            if (price == null || price.signum() <= 0) {
                status = "UNAVAILABLE";
                if (notes == null) {
                    notes = "No current web price found with sufficient certainty.";
                }
            } else if (!citations.isEmpty()) {
                status = "VERIFIED_WEB_SOURCE";
            } else {
                status = "ESTIMATE_UNVERIFIED";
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
            String notes,
            List<Citation> citations) { }
}
