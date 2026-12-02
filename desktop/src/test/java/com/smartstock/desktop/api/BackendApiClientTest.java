package com.smartstock.desktop.api;

import com.smartstock.desktop.config.ApplicationConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackendApiClientTest {
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void reportsHealthyBackendResponse() throws Exception {
        startServer(exchange -> respond(exchange, 200, "{\"status\":\"ok\",\"service\":\"backend\"}"));

        HealthStatus status = createClient().checkHealth().get(3, TimeUnit.SECONDS);

        assertTrue(status.available());
    }

    @Test
    void reportsUnhealthyStatusOrHttpResponse() throws Exception {
        startServer(exchange -> respond(exchange, 503, "{\"status\":\"down\"}"));

        HealthStatus status = createClient().checkHealth().get(3, TimeUnit.SECONDS);

        assertFalse(status.available());
        assertTrue(status.message().contains("503"));
    }

    @Test
    void attachesBearerTokenAndClearsSessionAfterUnauthorizedResponse() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicInteger currentUserStatus = new AtomicInteger(200);
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else if ("/api/v1/auth/me".equals(path)) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                respond(
                        exchange,
                        currentUserStatus.get(),
                        currentUserStatus.get() == 200
                                ? currentUserJson()
                                : "{\"status\":401,\"detail\":\"Session expired\",\"code\":\"INVALID_CREDENTIALS\"}");
            } else {
                respond(exchange, 404, "{}");
            }
        });
        BackendApiClient client = createClient();

        ShopProfile signedIn = client.login(new LoginRequest("owner@example.com", "StrongPassword1!"))
                .get(3, TimeUnit.SECONDS);
        ShopProfile current = client.currentUser().get(3, TimeUnit.SECONDS);

        assertEquals("Corner Shop", signedIn.shopName());
        assertEquals("Owner Name", current.ownerName());
        assertEquals("Bearer test-access-token", authorization.get());
        assertFalse(signedIn.toString().contains("test-access-token"));

        currentUserStatus.set(401);
        CompletionException failure = assertThrows(CompletionException.class, () -> client.currentUser().join());
        assertEquals(401, ((ApiException) failure.getCause()).statusCode());
        assertTrue(client.currentProfile().isEmpty());
    }

    @Test
    void registrationSendsOwnerAndShopDetailsAndStoresNoPublicToken() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        startServer(exchange -> {
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 201, authResponse(Instant.now().plusSeconds(600)));
        });
        BackendApiClient client = createClient();

        ShopProfile profile = client.register(new OwnerRegistrationRequest(
                        "Corner Shop",
                        "Main Street",
                        "Owner Name",
                        "owner@example.com",
                        "StrongPassword1!",
                        "StrongPassword1!"))
                .get(3, TimeUnit.SECONDS);

        assertEquals("Corner Shop", profile.shopName());
        assertTrue(requestBody.get().contains("\"passwordConfirmation\":\"StrongPassword1!\""));
        assertFalse(profile.toString().contains("test-access-token"));
        client.logout();
        assertTrue(client.currentProfile().isEmpty());
    }

    @Test
    void expiredAuthenticationResponseIsNotStored() throws Exception {
        startServer(exchange -> respond(exchange, 200, authResponse(Instant.now().minusSeconds(1))));
        BackendApiClient client = createClient();

        CompletionException failure = assertThrows(
                CompletionException.class,
                () -> client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).join());

        assertTrue(failure.getCause() instanceof ApiException);
        assertTrue(client.currentProfile().isEmpty());
    }

    @Test
    void catalogAndInventoryRequestsUseAuthenticatedSession() throws Exception {
        AtomicReference<String> requestedPath = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        startServer(exchange -> {
            requestedPath.set(exchange.getRequestURI().toASCIIString());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else if ("/api/v1/products".equals(exchange.getRequestURI().getPath())
                    && "POST".equals(exchange.getRequestMethod())) {
                respond(exchange, 201, productJson());
            } else if ("/api/v1/products".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, """
                        [{"id":7,"name":"Rice","sku":"RICE-1","category":"Pantry","unit":"kg",
                          "purchasePrice":2.5,"sellingPrice":null,"lowStockThreshold":2,
                          "active":true,"currentStock":12.5,"lowStock":false}]
                        """);
            } else if ("/api/v1/products/7".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, productJson());
            } else if ("/api/v1/products/7/deactivate".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, productJson());
            } else if ("/api/v1/inventory/products/7/movements".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, "[" + movementJson() + "]");
            } else if ("/api/v1/inventory/products/7/adjustments".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 201, adjustmentJson());
            } else {
                respond(exchange, 404, "{}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        ProductInfo created = client.createProduct(new CreateProductRequest(
                        "Rice", "RICE-1", "Pantry", "kg", java.math.BigDecimal.valueOf(2.5),
                        null, java.math.BigDecimal.valueOf(2), java.math.BigDecimal.ZERO))
                .get(3, TimeUnit.SECONDS);
        assertEquals("Rice", created.name());
        assertEquals("Bearer test-access-token", authorization.get());

        List<ProductInfo> products = client.listProducts("Rice & Beans").get(3, TimeUnit.SECONDS);

        assertEquals(1, products.size());
        assertEquals("Rice", products.get(0).name());
        assertTrue(requestedPath.get().contains("search=Rice+%26+Beans"));
        assertEquals("Bearer test-access-token", authorization.get());

        assertEquals("Rice", client.getProduct(7L).get(3, TimeUnit.SECONDS).name());
        assertEquals("Rice", client.updateProduct(7L, new UpdateProductRequest(
                        "Rice", "RICE-1", "Pantry", "kg", java.math.BigDecimal.valueOf(2.5),
                        null, java.math.BigDecimal.valueOf(2)))
                .get(3, TimeUnit.SECONDS).name());
        assertEquals("Rice", client.deactivateProduct(7L).get(3, TimeUnit.SECONDS).name());
        List<StockMovementInfo> movements = client.listStockMovements(7L).get(3, TimeUnit.SECONDS);
        assertEquals("Opening stock", movements.get(0).reason());

        StockMovementInfo movement = client.adjustStock(
                        7L, new StockAdjustmentRequest(java.math.BigDecimal.ONE, "Stock count"))
                .get(3, TimeUnit.SECONDS);

        assertEquals("Stock count", movement.reason());
        assertEquals("Bearer test-access-token", authorization.get());
    }

    @Test
    void aiEndpointsUseAuthenticatedSessionAndParseResponses() throws Exception {
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else if ("/api/v1/ai/status".equals(path)) {
                respond(exchange, 200, """
                        {"status":"ok","supported_capabilities":["inventory-insights","demand-forecast","procurement-recommendations"]}
                        """);
            } else if ("/api/v1/ai/inventory-insights".equals(path)) {
                respond(exchange, 200, """
                        {"analyzed_at":"2026-11-25T12:00:00Z","product_count":1,"low_stock_count":1,"out_of_stock_count":0,
                         "risks":[{"product_id":7,"product_name":"Rice","sku":"RICE-1","unit":"kg",
                                   "current_stock":1.5,"low_stock_threshold":2.0,"risk_type":"approaching_threshold",
                                   "reason":"Low stock","confidence":"high","data_sufficiency":"sufficient"}]}
                        """);
            } else if ("/api/v1/ai/demand-forecast".equals(path)) {
                respond(exchange, 200, """
                        {"product_id":7,"forecast_horizon_days":30,"predicted_total_quantity":45.0,
                         "uncertainty":"none","confidence":"medium","data_sufficiency":"sufficient",
                         "model_or_rule":"linear_regression_time_trend","reason":"Verified history"}
                        """);
            } else if ("/api/v1/ai/procurement-recommendations".equals(path)) {
                respond(exchange, 200, """
                        {"analyzed_at":"2026-11-25T12:00:00Z",
                         "recommendations":[{"product_id":7,"recommendation_type":"replenish",
                                             "current_stock":1.5,"forecast_demand":45.0,"suggested_quantity":43.5,
                                             "reason":"Lead time demand","confidence":"medium",
                                             "data_sufficiency":"sufficient","model_or_rule":"linear_regression_plus_lead_time"}]}
                        """);
            } else {
                respond(exchange, 404, "{}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        AiDtos.StatusResponse status = client.aiStatus().get(3, TimeUnit.SECONDS);
        assertEquals("ok", status.status());
        assertEquals(3, status.supportedCapabilities().size());

        AiDtos.InventoryInsightsResponse inventory = client.aiInventoryInsights().get(3, TimeUnit.SECONDS);
        assertEquals(1, inventory.productCount());
        assertEquals("approaching_threshold", inventory.risks().get(0).riskType());

        AiDtos.DemandForecastResponse forecast = client.aiDemandForecast(
                new AiDtos.DemandForecastRequest(7L, 30)).get(3, TimeUnit.SECONDS);
        assertEquals(7L, forecast.productId());
        assertEquals("linear_regression_time_trend", forecast.modelOrRule());

        AiDtos.ProcurementRecommendationsResponse recs = client.aiProcurementRecommendations(
                new AiDtos.ProcurementRecommendationsRequest(7, 30, null)).get(3, TimeUnit.SECONDS);
        assertEquals(1, recs.recommendations().size());
        assertEquals("replenish", recs.recommendations().get(0).recommendationType());
    }

    @Test
    void createsSaleWithOnlyClientSuppliedInputsAndParsesAuthoritativeResponse() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
                return;
            }
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            respond(exchange, 201, saleJson());
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        SaleResponse sale = client.createSale(new CreateSaleRequest(
                        List.of(new SaleItemRequest(7L, new BigDecimal("2"), new BigDecimal("25.00"))),
                        new BigDecimal("5.00"), new BigDecimal("5.00"), "CASH"))
                .get(3, TimeUnit.SECONDS);

        assertEquals("Bearer test-access-token", authorization.get());
        assertTrue(requestBody.get().contains("\"productId\":7"));
        assertTrue(requestBody.get().contains("\"quantity\":2"));
        assertTrue(requestBody.get().contains("\"discountAmount\":5.00"));
        assertTrue(requestBody.get().contains("\"taxRate\":5.00"));
        assertFalse(requestBody.get().contains("subtotal"));
        assertFalse(requestBody.get().contains("taxAmount"));
        assertFalse(requestBody.get().contains("totalAmount"));
        assertEquals(41L, sale.id());
        assertEquals(new BigDecimal("47.2500"), sale.totalAmount());
        assertEquals("Rice", sale.items().get(0).productName());
    }

    @Test
    void retrievesSaleDetailAndParsesSalesPageEnvelope() throws Exception {
        AtomicReference<String> requestedPath = new AtomicReference<>();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                requestedPath.set(exchange.getRequestURI().toASCIIString());
                if ("/api/v1/sales/41".equals(exchange.getRequestURI().getPath())) {
                    respond(exchange, 200, saleJson());
                } else {
                    respond(exchange, 200, """
                            {"content":[%s],"pageable":{"pageNumber":2,"pageSize":5,"offset":10,"paged":true,"unpaged":false,"sort":{"empty":true}},
                             "totalElements":11,"totalPages":3,"size":5,"number":2,"numberOfElements":1,
                             "first":false,"last":true,"empty":false,"sort":{"empty":true}}
                            """.formatted(saleJson()));
                }
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        SaleResponse detail = client.getSale(41L).get(3, TimeUnit.SECONDS);
        assertEquals(41L, detail.id());
        assertEquals("/api/v1/sales/41", requestedPath.get());

        SalesPageResponse page = client.listSales(2, 5, null, null).get(3, TimeUnit.SECONDS);
        assertEquals(11L, page.totalElements());
        assertEquals(3, page.totalPages());
        assertEquals(5, page.size());
        assertEquals(2, page.number());
        assertEquals(2, page.pageable().pageNumber());
        assertEquals(41L, page.content().get(0).id());
        assertTrue(requestedPath.get().contains("page=2&size=5"));
    }

    @Test
    void missingSaleReturnsBackendNotFoundError() throws Exception {
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                respond(exchange, 404,
                        "{\"status\":404,\"detail\":\"Sale was not found.\",\"code\":\"SALE_NOT_FOUND\"}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        CompletionException failure = assertThrows(
                CompletionException.class,
                () -> client.getSale(999L).join());

        assertTrue(failure.getCause() instanceof ApiException);
        ApiException apiException = (ApiException) failure.getCause();
        assertEquals(404, apiException.statusCode());
        assertEquals("SALE_NOT_FOUND", apiException.code());
        assertEquals("Sale was not found.", apiException.getMessage());
    }

    @Test
    void encodesDateQueryParametersAndParsesSalesSummary() throws Exception {
        AtomicReference<String> requestedPath = new AtomicReference<>();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                requestedPath.set(exchange.getRequestURI().toASCIIString());
                if ("/api/v1/sales/summary".equals(exchange.getRequestURI().getPath())) {
                    respond(exchange, 200, """
                            {"subtotal":100.0000,"discountAmount":5.0000,"taxAmount":4.7500,
                             "totalAmount":99.7500,"saleCount":2}
                            """);
                } else {
                    respond(exchange, 200, """
                            {"content":[],"pageable":{"pageNumber":0,"pageSize":20,"offset":0,"paged":true,"unpaged":false},
                             "totalElements":2,"totalPages":1,"size":20,"number":0,"numberOfElements":0,
                             "first":true,"last":true,"empty":true}
                            """);
                }
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        Instant from = Instant.parse("2026-12-01T10:00:00Z");
        Instant to = Instant.parse("2026-12-02T10:00:00Z");

        SalesPageResponse page = client.listSales(0, 20, from, to).get(3, TimeUnit.SECONDS);
        assertTrue(requestedPath.get().contains("from=2026-12-01T10%3A00%3A00Z"));
        assertTrue(requestedPath.get().contains("to=2026-12-02T10%3A00%3A00Z"));
        assertEquals(2L, page.totalElements());

        SalesSummaryResponse summary = client.getSalesSummary(from, to).get(3, TimeUnit.SECONDS);
        assertTrue(requestedPath.get().startsWith("/api/v1/sales/summary?"));
        assertTrue(requestedPath.get().contains("from=2026-12-01T10%3A00%3A00Z"));
        assertTrue(requestedPath.get().contains("to=2026-12-02T10%3A00%3A00Z"));
        assertEquals(new BigDecimal("99.7500"), summary.totalAmount());
        assertEquals(2L, summary.saleCount());
    }

    @Test
    void missingSummaryFromReturnsFailedFutureWithoutSendingRequest() throws Exception {
        AtomicInteger requestCount = new AtomicInteger();
        startServer(exchange -> {
            requestCount.incrementAndGet();
            respond(exchange, 200, "{}");
        });
        BackendApiClient client = createClient();

        CompletionException failure = assertThrows(
                CompletionException.class,
                () -> client.getSalesSummary(null, Instant.parse("2026-12-02T10:00:00Z")).join());

        assertTrue(failure.getCause() instanceof ApiException);
        ApiException apiException = (ApiException) failure.getCause();
        assertEquals("INVALID_DATE_RANGE", apiException.code());
        assertEquals("Both 'from' and 'to' dates are required for a sales summary.", apiException.getMessage());
        assertEquals(0, requestCount.get());
    }

    @Test
    void missingSummaryToReturnsFailedFutureWithoutSendingRequest() throws Exception {
        AtomicInteger requestCount = new AtomicInteger();
        startServer(exchange -> {
            requestCount.incrementAndGet();
            respond(exchange, 200, "{}");
        });
        BackendApiClient client = createClient();

        CompletionException failure = assertThrows(
                CompletionException.class,
                () -> client.getSalesSummary(Instant.parse("2026-12-01T10:00:00Z"), null).join());

        assertTrue(failure.getCause() instanceof ApiException);
        ApiException apiException = (ApiException) failure.getCause();
        assertEquals("INVALID_DATE_RANGE", apiException.code());
        assertEquals("Both 'from' and 'to' dates are required for a sales summary.", apiException.getMessage());
        assertEquals(0, requestCount.get());
    }

    @Test
    void salesErrorsClearUnauthorizedSessionAndPropagateValidationAndStockConflictsWithoutRetry() throws Exception {
        AtomicInteger salePosts = new AtomicInteger();
        AtomicInteger responseStatus = new AtomicInteger(401);
        AtomicReference<String> responseCode = new AtomicReference<>("INVALID_CREDENTIALS");
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                salePosts.incrementAndGet();
                int status = responseStatus.get();
                respond(exchange, status, "{\"status\":" + status
                        + ",\"detail\":\"Sale rejected\",\"code\":\"" + responseCode.get() + "\"}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        CreateSaleRequest request = new CreateSaleRequest(
                List.of(new SaleItemRequest(7L, BigDecimal.ONE, new BigDecimal("25.00"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH");

        CompletionException unauthorized = assertThrows(CompletionException.class, () -> client.createSale(request).join());
        assertEquals(401, ((ApiException) unauthorized.getCause()).statusCode());
        assertTrue(client.currentProfile().isEmpty());
        assertEquals(1, salePosts.get());

        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        responseStatus.set(400);
        responseCode.set("VALIDATION_ERROR");
        CompletionException invalid = assertThrows(CompletionException.class, () -> client.createSale(request).join());
        assertEquals("VALIDATION_ERROR", ((ApiException) invalid.getCause()).code());

        responseStatus.set(409);
        responseCode.set("INSUFFICIENT_STOCK");
        CompletionException stock = assertThrows(CompletionException.class, () -> client.createSale(request).join());
        assertEquals(409, ((ApiException) stock.getCause()).statusCode());
        assertEquals(3, salePosts.get());
    }

    @Test
    void saleNetworkFailurePropagatesThroughFuture() throws Exception {
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                throw new IOException("simulated connection handler failure");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        CompletionException failure = assertThrows(CompletionException.class, () -> client.getSale(41L).join());
        assertTrue(failure.getCause() instanceof IOException
                || failure.getCause() instanceof java.net.http.HttpTimeoutException);
    }

    @Test
    void saleRequestTimeoutPropagatesThroughFuture() throws Exception {
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                try {
                    Thread.sleep(9_000);
                    respond(exchange, 200, saleJson());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                }
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        CompletionException failure = assertThrows(
                CompletionException.class,
                () -> client.getSale(41L).join());
        assertTrue(failure.getCause() instanceof java.net.http.HttpTimeoutException);
    }

    private static String saleJson() {
        return """
                {"id":41,"soldAt":"2026-12-01T10:00:00Z","subtotal":50.0000,"discountAmount":5.0000,
                 "taxRate":5.0000,"taxAmount":2.2500,"totalAmount":47.2500,"paymentMethod":"CASH",
                 "items":[{"productId":7,"productName":"Rice","lineNumber":1,"quantity":2,
                           "unit":"kg","unitPrice":25.00,"lineTotal":50.00}]}
                """;
    }

    private static String productJson() {
        return """
                {"id":7,"name":"Rice","sku":"RICE-1","category":"Pantry","unit":"kg",
                 "purchasePrice":2.5,"sellingPrice":null,"lowStockThreshold":2,
                 "active":true,"currentStock":12.5,"lowStock":false}
                """;
    }

    private static String movementJson() {
        return """
                {"id":40,"productId":7,"movementType":"OPENING","quantityDelta":0,
                 "unit":"kg","reason":"Opening stock","createdAt":"2026-11-22T00:00:00Z"}
                """;
    }

    private static String adjustmentJson() {
        return """
                {"id":41,"productId":7,"movementType":"ADJUSTMENT","quantityDelta":1,
                 "unit":"kg","reason":"Stock count","createdAt":"2026-11-22T00:00:00Z"}
                """;
    }

    private void startServer(com.sun.net.httpserver.HttpHandler handler) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", handler);
        server.start();
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] response = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, response.length);
        try (var output = exchange.getResponseBody()) {
            output.write(response);
        }
    }

    private BackendApiClient createClient() {
        URI baseUri = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
        return new BackendApiClient(HttpClient.newHttpClient(), new ApplicationConfig(baseUri));
    }

    private static String authResponse(Instant expiresAt) {
        return """
                {"accessToken":"test-access-token","tokenType":"Bearer","expiresAt":"%s",
                 "ownerId":10,"ownerName":"Owner Name","ownerEmail":"owner@example.com",
                 "shopId":100,"shopName":"Corner Shop","shopLocation":"Main Street"}
                """.formatted(expiresAt);
    }

    private static String currentUserJson() {
        return """
                {"ownerId":10,"ownerName":"Owner Name","ownerEmail":"owner@example.com",
                 "shopId":100,"shopName":"Corner Shop","shopLocation":"Main Street"}
                """;
    }
}
