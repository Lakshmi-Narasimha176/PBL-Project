package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/** Run explicitly against an isolated AI service containing the documented onion news fixture. */
class AiOpportunityLiveIT {
    @Test
    void liveServiceReturnsAdvisoryOpportunity() {
        String url = System.getenv("SMARTSTOCK_LIVE_AI_URL");
        assertNotNull(url, "Set SMARTSTOCK_LIVE_AI_URL to the isolated fixture service");
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        Map<String, Object> product = Map.of(
                "product_id", 1, "product_name", "Onion", "unit", "kg",
                "current_stock", 1, "low_stock_threshold", 5, "lead_time_days", 7,
                "market_area", "Bengaluru", "market_price_source", "Feed",
                "market_price_history", List.of(Map.of("date", today.minusDays(5).toString(), "price", 100),
                        Map.of("date", today.toString(), "price", 110)),
                "supplier_quotes", List.of(Map.of("supplier_id", 2, "supplier_name", "Grower",
                        "unit_price", 10, "available_quantity", 500, "lead_time_days", 7,
                        "quote_date", today.toString())));
        var client = new AiClient(new ObjectMapper(), url, Duration.ofSeconds(20));
        var response = client.post("/api/v1/ai/procurement-recommendations",
                Map.of("news_locality", "Karnataka", "available_budget", 1000, "products", List.of(product),
                        "observations", Map.of("1", IntStream.rangeClosed(1, 35)
                                .mapToObj(i -> Map.of("date", today.minusDays(i).toString(), "quantity", 3))
                                .toList())),
                AiDtos.ProcurementRecommendationsResponse.class);
        var recommendation = response.recommendations().getFirst();
        assertEquals("https://example.org/onion", recommendation.newsSignals().getFirst().url());
        assertEquals("consider_early_purchase", recommendation.opportunity().status());
        assertEquals("medium", recommendation.opportunity().confidence());
        assertEquals(0, recommendation.currentStock().compareTo(java.math.BigDecimal.ONE));
        assertTrue(recommendation.opportunity().limitations().stream().anyMatch(s -> s.contains("causation")));
    }
}
