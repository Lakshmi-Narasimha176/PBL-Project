package com.smartstock.desktop.api;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartstock.desktop.config.ApplicationConfig;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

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
    void dashboardUsesAuthenticatedShopEndpointAndRequestedDateRange() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                path.set(exchange.getRequestURI().toASCIIString());
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 200, """
                        {"inventory":{"totalProducts":12,"purchaseCostInventoryValue":42.50},
                         "sales":{"todaySales":10.25},"purchases":{"todayAmount":4.75},
                         "lowStock":[],"recentTransactions":[],"alerts":[],"summary":{},
                         "salesTrend":[],"purchaseTrend":[],"topSellingProducts":[],"inventoryByCategory":[]}
                        """);
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        DashboardInfo data = client.dashboard(30).get(3, TimeUnit.SECONDS);

        assertEquals("/api/v1/dashboard?days=30", path.get());
        assertEquals("Bearer test-access-token", authorization.get());
        assertEquals(12, data.inventory().totalProducts());
        assertEquals(new java.math.BigDecimal("42.50"), data.inventory().purchaseCostInventoryValue());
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
    void billingCreateAndHistoryUseAuthenticatedSessionAndFlatDiscountPayload() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> saleBody = new AtomicReference<>();
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else if ("/api/v1/sales".equals(path) && "POST".equals(exchange.getRequestMethod())) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                saleBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, 201, """
                        {"id":91,"soldAt":"2026-12-06T08:30:00Z","subtotal":100,"discountAmount":5,
                         "taxRate":7.5,"taxAmount":7.1250,"totalAmount":102.1250,"paymentMethod":"CASH",
                         "items":[{"productId":7,"productName":"Rice","lineNumber":1,"quantity":2,
                                   "unit":"kg","unitPrice":50,"lineTotal":100}]}
                        """);
            } else if ("/api/v1/sales".equals(path)) {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, 200, """
                        {"content":[{"id":91,"soldAt":"2026-12-06T08:30:00Z","subtotal":100,
                          "discountAmount":5,"taxRate":7.5,"taxAmount":7.1250,"totalAmount":102.1250,
                          "paymentMethod":"CASH","items":[{"productId":7,"productName":"Rice","lineNumber":1,
                          "quantity":2,"unit":"kg","unitPrice":50,"lineTotal":100}]}],
                         "number":0,"size":20,"totalElements":1,"totalPages":1,
                         "pageable":{"pageNumber":0,"pageSize":20,"offset":0,"paged":true,"unpaged":false},
                         "sort":{"empty":true,"sorted":false,"unsorted":true},"first":true,"last":true,
                         "numberOfElements":1,"empty":false}
                        """);
            } else respond(exchange, 404, "{}");
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        SaleInfo created = client.createSale(new SaleRequest(List.of(new SaleRequest.Item(7L,
                new java.math.BigDecimal("2"), new java.math.BigDecimal("50"))),
                new java.math.BigDecimal("5"), new java.math.BigDecimal("7.5"), "CASH"))
                .get(3, TimeUnit.SECONDS);
        SalesPage history = client.listSales(0, 20).get(3, TimeUnit.SECONDS);
        assertEquals(91L, created.id());
        assertEquals(91L, history.content().get(0).id());
        assertEquals(20, history.size());
        assertEquals(1, history.totalPages());
        assertTrue(saleBody.get().contains("\"discountAmount\":5"));
        assertTrue(saleBody.get().contains("\"taxRate\":7.5"));
        assertTrue(saleBody.get().contains("\"unitPrice\":50"));
        assertEquals("Bearer test-access-token", authorization.get());
    }

    @Test
    void purchaseLifecycleUsesAuthenticatedEndpointsAndPreservesDecimalPayloads() throws Exception {
        AtomicInteger authenticatedCalls = new AtomicInteger();
        AtomicReference<String> listQuery = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> createBody = new AtomicReference<>();
        String purchaseJson = """
                {"id":42,"supplierId":12,"supplierName":"Aarav Foods","purchasedAt":"2026-12-05T10:00:00Z",
                 "invoiceNumber":"INV-42","invoiceDate":"2026-12-05","paymentStatus":"UNPAID",
                 "paymentMethod":"CASH","notes":null,"status":"ORDERED","subtotal":12.5000,
                 "discountAmount":0.2500,"taxAmount":0.9188,"additionalCharges":1.0000,"totalAmount":14.1688,
                 "items":[{"id":71,"productId":7,"productName":"Rice","sku":"RICE-1","lineNumber":1,
                   "quantity":2.5000,"receivedQuantity":1.2500,"remainingQuantity":1.2500,"unit":"kg",
                   "unitCost":5.0000,"discountAmount":0.2500,"taxRate":7.5000,"taxAmount":0.9188,
                   "lineTotal":13.1688,"stockMovements":[{"movementId":90,"quantityAdded":1.2500,
                     "recordedAt":"2026-12-05T11:00:00Z"}]}]}
                """;
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
                return;
            }
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            authenticatedCalls.incrementAndGet();
            if ("/api/v1/purchases".equals(path) && "GET".equals(exchange.getRequestMethod())) {
                listQuery.set(exchange.getRequestURI().getRawQuery());
                respond(exchange, 200, """
                        {"content":[{"id":42,"supplierName":"Aarav Foods","invoiceNumber":"INV-42",
                          "purchasedAt":"2026-12-05T10:00:00Z","itemCount":1,"totalQuantity":2.5000,
                          "totalAmount":14.1688,"paymentStatus":"UNPAID","status":"ORDERED"}],
                         "totalElements":1,"totalPages":1,"number":0,"size":20}
                        """);
            } else {
                if ("POST".equals(exchange.getRequestMethod()) && "/api/v1/purchases".equals(path)) {
                    createBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                } else if (exchange.getRequestBody().available() > 0) {
                    exchange.getRequestBody().readAllBytes();
                }
                respond(exchange, 200, purchaseJson);
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!" )).get(3, TimeUnit.SECONDS);

        PurchasePage page = client.listPurchases("INV-42", "ORDERED", "UNPAID", 0, 20, "date_desc")
                .get(3, TimeUnit.SECONDS);
        PurchaseInfo details = client.getPurchase(42L).get(3, TimeUnit.SECONDS);
        PurchaseRequest request = new PurchaseRequest(12L, Instant.parse("2026-12-05T10:00:00Z"), "INV-42",
                java.time.LocalDate.of(2026, 12, 5), "UNPAID", "CASH", null,
                new java.math.BigDecimal("1.0000"), List.of(new PurchaseRequest.Item(7L,
                        new java.math.BigDecimal("2.5000"), new java.math.BigDecimal("5.0000"),
                        new java.math.BigDecimal("0.2500"), new java.math.BigDecimal("7.5000"))));
        client.createPurchase(request).get(3, TimeUnit.SECONDS);
        client.updatePurchase(42L, request).get(3, TimeUnit.SECONDS);
        client.orderPurchase(42L).get(3, TimeUnit.SECONDS);
        client.receivePurchase(42L, new ReceivePurchaseRequest(List.of(new ReceivePurchaseRequest.Item(
                71L, new java.math.BigDecimal("1.2500"), "BATCH-1", java.time.LocalDate.of(2027, 1, 1)))))
                .get(3, TimeUnit.SECONDS);
        client.updatePurchasePayment(42L, new UpdatePurchasePaymentRequest("PARTIAL", "CASH"))
                .get(3, TimeUnit.SECONDS);
        client.cancelPurchase(42L).get(3, TimeUnit.SECONDS);

        assertEquals(1L, page.totalElements());
        assertEquals(new java.math.BigDecimal("14.1688"), page.content().getFirst().totalAmount());
        assertEquals(new java.math.BigDecimal("1.2500"), details.items().getFirst().stockMovements().getFirst().quantityAdded());
        assertTrue(listQuery.get().contains("search=INV-42"));
        assertTrue(listQuery.get().contains("status=ORDERED"));
        assertTrue(createBody.get().contains("\"quantity\":2.5000"));
        assertTrue(createBody.get().contains("\"unitCost\":5.0000"));
        assertEquals("Bearer test-access-token", authorization.get());
        assertEquals(8, authenticatedCalls.get());
    }

    @Test
    void salesPageReadsNestedSpringPaginationMetadata() throws Exception {
        SalesPage page = new ObjectMapper().findAndRegisterModules().readValue("""
                {"content":[],"page":{"size":25,"number":2,"totalElements":61,"totalPages":3}}
                """, SalesPage.class);
        assertEquals(2, page.number());
        assertEquals(25, page.size());
        assertEquals(61, page.totalElements());
        assertEquals(3, page.totalPages());
    }

    @Test
    void supplierCrudStatusAndPurchaseHistoryUseAuthenticatedApi() throws Exception {
        AtomicInteger authenticatedCalls = new AtomicInteger();
        AtomicReference<String> createBody = new AtomicReference<>();
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
                return;
            }
            assertEquals("Bearer test-access-token", exchange.getRequestHeaders().getFirst("Authorization"));
            authenticatedCalls.incrementAndGet();
            String supplier = "{\"id\":12,\"name\":\"Aarav Foods\",\"contactPerson\":\"Aarav Mehta\","
                    + "\"phoneNumber\":\"9876543210\",\"emailAddress\":\"aarav@example.com\",\"fullAddress\":\"12 Main Road\","
                    + "\"city\":\"Pune\",\"state\":\"Maharashtra\",\"pinCode\":\"411001\",\"productsSupplied\":\"Rice\","
                    + "\"paymentTerms\":\"30 Days\",\"additionalNotes\":\"\",\"active\":true,\"createdAt\":\"2026-12-01T00:00:00Z\"}";
            if ("/api/v1/suppliers".equals(path) && "GET".equals(exchange.getRequestMethod())) {
                respond(exchange, 200, "[" + supplier + "]");
            } else if (path.equals("/api/v1/suppliers") && "POST".equals(exchange.getRequestMethod())) {
                createBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                respond(exchange, 201, supplier);
            } else if (path.equals("/api/v1/suppliers/12/purchases")) {
                respond(exchange, 200, "{\"content\":[],\"page\":{\"size\":20,\"number\":0,\"totalElements\":0,\"totalPages\":0}}");
            } else {
                respond(exchange, 200, supplier);
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        var request = new SupplierRequest("Aarav Foods", "Aarav Mehta", "9876543210", "aarav@example.com",
                "12 Main Road", "Pune", "Maharashtra", "411001", "Rice", "30 Days", "");
        assertEquals(12L, client.listSuppliers().get(3, TimeUnit.SECONDS).getFirst().id());
        assertEquals(12L, client.getSupplier(12L).get(3, TimeUnit.SECONDS).id());
        assertEquals(12L, client.createSupplier(request).get(3, TimeUnit.SECONDS).id());
        assertEquals(12L, client.updateSupplier(12L, request).get(3, TimeUnit.SECONDS).id());
        assertEquals(12L, client.setSupplierActive(12L, false).get(3, TimeUnit.SECONDS).id());
        assertEquals(0L, client.supplierPurchaseHistory(12L, 0, 20).get(3, TimeUnit.SECONDS).totalElements());
        assertTrue(createBody.get().contains("\"name\":\"Aarav Foods\""));
        assertEquals(6, authenticatedCalls.get());
    }

    @Test
    void billingBackendRejectionIsReturnedOnceWithoutRetry() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                attempts.incrementAndGet();
                respond(exchange, 422, "{\"detail\":\"Insufficient stock\",\"code\":\"INSUFFICIENT_STOCK\"}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        CompletionException failure = assertThrows(CompletionException.class, () -> client.createSale(
                new SaleRequest(List.of(new SaleRequest.Item(7L, java.math.BigDecimal.ONE,
                        java.math.BigDecimal.TEN)), java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, "CASH")).join());
        assertEquals(1, attempts.get());
        assertEquals("INSUFFICIENT_STOCK", ((ApiException) failure.getCause()).code());
        assertEquals("Insufficient stock", failure.getCause().getMessage());
    }

    @Test
    void reportsRequestUsesAuthenticatedSessionAndMapsRealReportPayload() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<String> query = new AtomicReference<>();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                query.set(exchange.getRequestURI().getRawQuery());
                respond(exchange, 200, """
                        {"from":"2026-12-01T00:00:00Z","to":"2026-12-02T00:00:00Z",
                         "sales":{"revenue":12.3400,"transactionCount":1,"byDay":[],
                          "byPaymentMethod":[],"bestSellers":[]},
                         "purchases":{"expenditure":0,"purchaseCount":0,"byDay":[],"bySupplier":[]},
                         "costOfGoodsSoldAvailable":false,"profitUnavailableReason":"No sale cost snapshot"}
                        """);
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        ReportsInfo result = client.reports(Instant.parse("2026-12-01T00:00:00Z"),
                Instant.parse("2026-12-02T00:00:00Z")).get(3, TimeUnit.SECONDS);
        assertEquals(new java.math.BigDecimal("12.3400"), result.sales().revenue());
        assertFalse(result.costOfGoodsSoldAvailable());
        assertEquals("Bearer test-access-token", authorization.get());
        assertTrue(query.get().contains("from=2026-12-01T00%3A00%3A00Z"));
        assertTrue(query.get().contains("to=2026-12-02T00%3A00%3A00Z"));
    }

    @Test
    void billingNetworkFailureIsSurfacedWithoutRetry() throws Exception {
        AtomicInteger saleRequests = new AtomicInteger();
        startServer(exchange -> {
            if ("/api/v1/auth/login".equals(exchange.getRequestURI().getPath())) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else {
                saleRequests.incrementAndGet();
                respond(exchange, 201, "{}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);
        server.stop(0);
        CompletionException failure = assertThrows(CompletionException.class, () -> client.createSale(
                new SaleRequest(List.of(new SaleRequest.Item(7L, java.math.BigDecimal.ONE,
                        java.math.BigDecimal.TEN)), java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, "CASH")).join());
        assertTrue(failure.getCause() instanceof java.io.IOException);
        assertEquals(0, saleRequests.get());
    }

    @Test
    void notificationsUseAuthenticatedApiAndMapPaginationAndSummary() throws Exception {
        AtomicReference<String> requestedPath = new AtomicReference<>();
        AtomicReference<String> notificationPath = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        startServer(exchange -> {
            String path = exchange.getRequestURI().getPath();
            requestedPath.set(exchange.getRequestURI().toASCIIString());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if ("/api/v1/auth/login".equals(path)) {
                respond(exchange, 200, authResponse(Instant.now().plusSeconds(600)));
            } else if ("/api/v1/notifications".equals(path)) {
                notificationPath.set(requestedPath.get());
                respond(exchange, 200, """
                        {"content":[{"id":17,"type":"LOW_STOCK","title":"Rice low",
                          "message":"Rice is below threshold","severity":"WARNING",
                          "relatedEntityType":"PRODUCT","relatedEntityId":7,
                          "createdAt":"2026-12-06T08:00:00Z","readAt":null,"resolvedAt":null}],
                         "totalElements":1,"totalPages":1,"number":0,"size":20}
                        """);
            } else if ("/api/v1/notifications/summary".equals(path)) {
                respond(exchange, 200, """
                        {"totalNotifications":1,"unreadNotifications":1,
                         "criticalAlerts":0,"readResolvedNotifications":0}
                        """);
            } else {
                respond(exchange, 404, "{}");
            }
        });
        BackendApiClient client = createClient();
        client.login(new LoginRequest("owner@example.com", "StrongPassword1!")).get(3, TimeUnit.SECONDS);

        NotificationPage page = client.listNotifications(0, 20, "LOW_STOCK", null, false, null, "rice & milk")
                .get(3, TimeUnit.SECONDS);
        NotificationSummary summary = client.notificationSummary().get(3, TimeUnit.SECONDS);

        assertEquals(17L, page.content().getFirst().id());
        assertEquals("LOW_STOCK", page.content().getFirst().type());
        assertEquals(1L, page.totalElements());
        assertTrue(notificationPath.get().contains("search=rice+%26+milk"));
        assertEquals(1L, summary.unreadNotifications());
        assertEquals("Bearer test-access-token", authorization.get());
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
