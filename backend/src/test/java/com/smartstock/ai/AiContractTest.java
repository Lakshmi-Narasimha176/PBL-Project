package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

/**
 * Contract tests verifying:
 * 1. Java correctly deserializes Python response shapes (String analyzed_at, etc.).
 * 2. HTTP 422 response body is captured and included in the exception message.
 * 3. Java correctly serializes payloads that Python accepts (string decimals, snake_case keys).
 * 4. Response optional fields (null BigDecimal in evaluation_metrics) round-trip cleanly.
 */
class AiContractTest {

    private static final String ANALYZED_AT_ISO = "2026-11-25T12:00:00.123456+00:00";

    private HttpServer server;
    private AiClient client;
    private ObjectMapper objectMapper;
    private int port;

    @BeforeEach
    void setUp() throws IOException {
        objectMapper = new ObjectMapper();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        port = server.getAddress().getPort();
        client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(3));
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void procurementRecommendationRetainsNewsProvenance() throws Exception {
        AiDtos.ProcurementRecommendation recommendation = objectMapper.readValue("""
                {"product_id": 7, "news_signals": [{
                  "headline": "Karnataka onion supply disruption",
                  "url": "https://example.org/onion", "source": "PIB",
                  "published_at": "2026-12-14T10:00:00Z", "retrieved_at": "2026-12-15T10:00:00Z",
                  "category": "supply_disruption", "region": "Karnataka",
                  "relevance_score": 0.9, "local_match": true
                }]}
                """, AiDtos.ProcurementRecommendation.class);
        assertEquals("https://example.org/onion", recommendation.newsSignals().getFirst().url());
        assertTrue(recommendation.newsSignals().getFirst().localMatch());
    }

    @Test
    void procurementResponsePreservesOpportunityEvidenceAndLimitations() {
        respondWith(200, """
                {
                  "analyzed_at": "2026-12-15T10:00:00Z",
                  "recommendations": [{
                    "product_id": 7, "suggested_quantity": 5,
                    "opportunity": {
                      "status": "review", "confidence": "low",
                      "reported_regions": ["Karnataka"], "producing_regions": ["Karnataka"],
                      "local_observed_change_percent": null, "estimated_transmission_days": null,
                      "stock_coverage_days": 2, "supplier_lead_days": 3,
                      "evidence": ["PIB: possible crop shortage"],
                      "limitations": ["Local observations are insufficient."]
                    }
                  }]
                }
                """, "/api/v1/ai/procurement-recommendations");
        var response = client.post("/api/v1/ai/procurement-recommendations",
                Map.of("products", List.of()), AiDtos.ProcurementRecommendationsResponse.class);
        var opportunity = response.recommendations().getFirst().opportunity();
        assertEquals("review", opportunity.status());
        assertEquals("low", opportunity.confidence());
        assertEquals(List.of("Karnataka"), opportunity.producingRegions());
        assertEquals(List.of("PIB: possible crop shortage"), opportunity.evidence());
        assertEquals(List.of("Local observations are insufficient."), opportunity.limitations());
    }

    // -----------------------------------------------------------------------
    // InventoryInsightsResponse deserialization
    // -----------------------------------------------------------------------

    @Test
    void inventoryInsightsResponseDeserializesStringAnalyzedAt() {
        String json = """
                {
                  "analyzed_at": "%s",
                  "product_count": 2,
                  "low_stock_count": 1,
                  "out_of_stock_count": 0,
                  "risks": []
                }
                """.formatted(ANALYZED_AT_ISO);
        respondWith(200, json, "/api/v1/ai/inventory-insights");

        AiDtos.InventoryInsightsResponse response =
                client.post("/api/v1/ai/inventory-insights",
                        Map.of("products", List.of()), AiDtos.InventoryInsightsResponse.class);

        assertNotNull(response);
        assertEquals(ANALYZED_AT_ISO, response.analyzedAt());
        assertEquals(2, response.productCount());
        assertEquals(1, response.lowStockCount());
    }

    @Test
    void inventoryInsightsResponseDeserializesRisks() {
        String json = """
                {
                  "analyzed_at": "%s",
                  "product_count": 1,
                  "low_stock_count": 1,
                  "out_of_stock_count": 0,
                  "risks": [
                    {
                      "product_id": 7,
                      "product_name": "Rice",
                      "sku": "RICE-01",
                      "unit": "kg",
                      "current_stock": 3.0,
                      "low_stock_threshold": 5.0,
                      "risk_type": "approaching_threshold",
                      "stock_coverage_days": null,
                      "forecast_demand": null,
                      "reason": "Stock below threshold",
                      "confidence": "high",
                      "data_sufficiency": "insufficient"
                    }
                  ]
                }
                """.formatted(ANALYZED_AT_ISO);
        respondWith(200, json, "/api/v1/ai/inventory-insights");

        AiDtos.InventoryInsightsResponse response =
                client.post("/api/v1/ai/inventory-insights",
                        Map.of("products", List.of()), AiDtos.InventoryInsightsResponse.class);

        assertNotNull(response);
        assertEquals(1, response.risks().size());
        AiDtos.InventoryRisk risk = response.risks().get(0);
        assertEquals(7L, risk.productId());
        assertEquals("approaching_threshold", risk.riskType());
    }

    // -----------------------------------------------------------------------
    // DemandForecastResponse deserialization
    // -----------------------------------------------------------------------

    @Test
    void demandForecastResponseDeserializesNullEvaluationMetricsValues() {
        String json = """
                {
                  "product_id": 7,
                  "forecast_horizon_days": 30,
                  "predicted_daily_quantities": [0.0],
                  "predicted_total_quantity": 0.0,
                  "uncertainty": "high",
                  "confidence": "low",
                  "data_sufficiency": "insufficient",
                  "model_or_rule": "baseline_recent_average",
                  "evaluation_metrics": {"mae": null, "rmse": null, "wape": null},
                  "reason": "No history"
                }
                """;
        respondWith(200, json, "/api/v1/ai/demand-forecast");

        AiDtos.DemandForecastResponse response =
                client.post("/api/v1/ai/demand-forecast",
                        Map.of("product", Map.of(), "horizon_days", 30, "observations", List.of()),
                        AiDtos.DemandForecastResponse.class);

        assertNotNull(response);
        assertEquals(7L, response.productId());
        Map<String, java.math.BigDecimal> metrics = response.evaluationMetrics();
        assertNotNull(metrics);
        assertTrue(metrics.containsKey("mae"));
        // null values in the dict are acceptable — Java Map allows null values
    }

    // -----------------------------------------------------------------------
    // ProcurementRecommendationsResponse deserialization
    // -----------------------------------------------------------------------

    @Test
    void procurementResponseDeserializesStringAnalyzedAt() {
        String json = """
                {
                  "analyzed_at": "%s",
                  "recommendations": [
                    {
                      "product_id": 1,
                      "recommendation_type": "replenish",
                      "current_stock": 2.0,
                      "forecast_demand": null,
                      "suggested_quantity": 3.0,
                      "reason": "Below threshold",
                      "confidence": "high",
                      "data_sufficiency": "insufficient",
                      "model_or_rule": "fixed_reorder_threshold"
                    }
                  ]
                }
                """.formatted(ANALYZED_AT_ISO);
        respondWith(200, json, "/api/v1/ai/procurement-recommendations");

        AiDtos.ProcurementRecommendationsResponse response =
                client.post("/api/v1/ai/procurement-recommendations",
                        Map.of("products", List.of(), "horizon_days", 30, "observations", Map.of()),
                        AiDtos.ProcurementRecommendationsResponse.class);

        assertNotNull(response);
        assertEquals(ANALYZED_AT_ISO, response.analyzedAt());
        assertEquals(1, response.recommendations().size());
        assertEquals("replenish", response.recommendations().get(0).recommendationType());
    }

    // -----------------------------------------------------------------------
    // 422 response body is included in exception message
    // -----------------------------------------------------------------------

    @Test
    void http422ResponseBodyIncludedInExceptionMessage() {
        String validationDetail = "{\"detail\":[{\"loc\":[\"body\",\"products\"],\"msg\":\"Field required\",\"type\":\"missing\"}]}";
        respondWith(422, validationDetail, "/api/v1/ai/inventory-insights");

        AiIntegrationException thrown = assertThrows(
                AiIntegrationException.class,
                () -> client.post("/api/v1/ai/inventory-insights",
                        Map.of("wrong_field", "oops"), AiDtos.InventoryInsightsResponse.class));

        assertTrue(thrown.getMessage().contains("rejected"),
                "Exception message must mention rejection");
        assertTrue(thrown.getMessage().contains("validation error") || thrown.getMessage().contains("422"),
                "Exception message must include context about validation failure");
        assertTrue(thrown.getMessage().contains("Field required")
                        || thrown.getMessage().contains("products"),
                "Exception message must include the validation detail body. Got: " + thrown.getMessage());
    }

    // -----------------------------------------------------------------------
    // Payload JSON format verification
    // -----------------------------------------------------------------------

    @Test
    void inventoryInsightsPayloadHasSnakeCaseKeysAndStringDecimals() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        server.createContext("/api/v1/ai/inventory-insights", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = "{\"analyzed_at\":\"2026-01-01T00:00:00Z\",\"product_count\":1,\"low_stock_count\":0,\"out_of_stock_count\":0,\"risks\":[]}".getBytes();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });

        // Build a payload matching what AiIntegrationService builds
        java.util.Map<String, Object> product = new java.util.LinkedHashMap<>();
        product.put("product_id", 7L);
        product.put("product_name", "Rice");
        product.put("sku", null);
        product.put("unit", "kg");
        product.put("current_stock", "10.0000");
        product.put("low_stock_threshold", "5.0000");
        product.put("purchase_price", null);
        product.put("lead_time_days", null);
        product.put("budget", null);

        client.post("/api/v1/ai/inventory-insights",
                Map.of("products", List.of(product)), AiDtos.InventoryInsightsResponse.class);

        String body = capturedBody.get();
        assertNotNull(body, "Request body must have been captured");
        // Verify snake_case keys exist
        assertTrue(body.contains("\"product_id\""), "product_id key must be snake_case");
        assertTrue(body.contains("\"product_name\""), "product_name key must be snake_case");
        assertTrue(body.contains("\"current_stock\""), "current_stock key must be snake_case");
        assertTrue(body.contains("\"low_stock_threshold\""), "low_stock_threshold key must be snake_case");
        // Verify string decimals
        assertTrue(body.contains("\"10.0000\""), "current_stock must be a quoted decimal string");
        assertTrue(body.contains("\"5.0000\""), "low_stock_threshold must be a quoted decimal string");
    }

    @Test
    void demandForecastPayloadStructure() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        server.createContext("/api/v1/ai/demand-forecast", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] resp = ("{\"product_id\":7,\"forecast_horizon_days\":14," +
                    "\"predicted_daily_quantities\":[0.0],\"predicted_total_quantity\":0.0," +
                    "\"uncertainty\":\"high\",\"confidence\":\"low\",\"data_sufficiency\":\"insufficient\"," +
                    "\"model_or_rule\":\"baseline_recent_average\",\"evaluation_metrics\":{},\"reason\":\"No history\"}").getBytes();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, resp.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(resp);
            }
        });

        java.util.Map<String, Object> product = new java.util.LinkedHashMap<>();
        product.put("product_id", 7L);
        product.put("product_name", "Rice");
        product.put("sku", null);
        product.put("unit", "kg");
        product.put("current_stock", "10.0000");
        product.put("low_stock_threshold", "5.0000");
        product.put("purchase_price", null);
        product.put("lead_time_days", null);
        product.put("budget", null);

        java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("product", product);
        payload.put("horizon_days", 14);
        payload.put("observations", List.of());

        client.post("/api/v1/ai/demand-forecast", payload, AiDtos.DemandForecastResponse.class);

        String body = capturedBody.get();
        assertNotNull(body);
        assertTrue(body.contains("\"product\""), "Must have top-level 'product' key");
        assertTrue(body.contains("\"horizon_days\""), "Must have snake_case horizon_days");
        assertTrue(body.contains("\"observations\""), "Must have observations key");
        assertFalse(body.contains("\"horizonDays\""), "Must not have camelCase horizonDays");
        assertFalse(body.contains("\"productId\""), "Must not have camelCase productId at top level");
    }

    // -----------------------------------------------------------------------
    // Helper
    // -----------------------------------------------------------------------

    private void respondWith(int statusCode, String body, String path) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(statusCode, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
    }
}
