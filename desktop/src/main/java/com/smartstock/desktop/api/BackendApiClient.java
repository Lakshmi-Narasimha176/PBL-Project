package com.smartstock.desktop.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.smartstock.desktop.config.ApplicationConfig;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeParseException;
import java.time.Duration;
import java.time.Instant;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.regex.Pattern;

public final class BackendApiClient implements BackendApi {
    private static final Pattern HEALTHY_STATUS = Pattern.compile("\"status\"\\s*:\\s*\"ok\"");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(8);

    private final HttpClient httpClient;
    private final ApplicationConfig config;
    private final ObjectMapper objectMapper;
    private volatile Session session;
    private volatile Runnable unauthorizedHandler = () -> { };

    public BackendApiClient(HttpClient httpClient, ApplicationConfig config) {
        this(httpClient, config, new ObjectMapper().findAndRegisterModules());
    }

    BackendApiClient(HttpClient httpClient, ApplicationConfig config, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.config = config;
        this.objectMapper = objectMapper;
        this.objectMapper.disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
        this.objectMapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        SimpleModule timeModule = new SimpleModule();
        timeModule.addDeserializer(Instant.class, new StdDeserializer<>(Instant.class) {
            @Override
            public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                return Instant.parse(parser.getValueAsString());
            }
        });
        this.objectMapper.registerModule(timeModule);
    }

    @Override
    public CompletableFuture<HealthStatus> checkHealth() {
        HttpRequest request = HttpRequest.newBuilder(config.healthEndpoint())
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json")
                .GET()
                .build();

        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() != 200) {
                        return HealthStatus.disconnected("Backend returned HTTP " + response.statusCode());
                    }
                    if (!HEALTHY_STATUS.matcher(response.body()).find()) {
                        return HealthStatus.disconnected("Backend health check did not report status ok");
                    }
                    return HealthStatus.connected();
                })
                .exceptionally(error -> HealthStatus.disconnected("Unable to reach backend: " + describe(error)));
    }

    @Override
    public CompletableFuture<ShopProfile> register(OwnerRegistrationRequest request) {
        return sendJson("POST", "/api/v1/auth/register", request, AuthResponse.class, false)
                .thenApply(this::storeSession);
    }

    @Override
    public CompletableFuture<ShopProfile> login(LoginRequest request) {
        return sendJson("POST", "/api/v1/auth/login", request, AuthResponse.class, false)
                .thenApply(this::storeSession);
    }

    @Override
    public CompletableFuture<ShopProfile> currentUser() {
        if (activeSession().isEmpty()) {
            return CompletableFuture.failedFuture(
                    new ApiException(401, "SESSION_REQUIRED", "Please sign in to continue."));
        }
        return sendJson("GET", "/api/v1/auth/me", null, CurrentUserResponse.class, true)
                .thenApply(response -> new ShopProfile(
                        response.ownerId(),
                        response.ownerName(),
                        response.ownerEmail(),
                        response.shopId(),
                        response.shopName(),
                        response.shopLocation()));
    }

    @Override
    public CompletableFuture<ShopSettingsProfile> shopProfile() {
        return sendJson("GET", "/api/v1/shop-profile", null, ShopSettingsProfile.class, true);
    }

    @Override
    public CompletableFuture<ShopSettingsProfile> updateShopProfile(UpdateShopProfileRequest request) {
        return sendJson("PUT", "/api/v1/shop-profile", request, ShopSettingsProfile.class, true)
                .thenApply(this::updateSessionProfile);
    }

    @Override
    public CompletableFuture<DashboardInfo> dashboard(int days) {
        if (days < 7 || days > 90) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Dashboard range must be 7 to 90 days."));
        }
        return sendJson("GET", "/api/v1/dashboard?days=" + days, null, DashboardInfo.class, true);
    }

    @Override
    public CompletableFuture<List<ProductInfo>> listProducts(String search) {
        String path = "/api/v1/products";
        if (search != null && !search.isBlank()) {
            path += "?search=" + URLEncoder.encode(search.trim(), StandardCharsets.UTF_8);
        }
        return sendJson("GET", path, null, ProductInfo[].class, true)
                .thenApply(Arrays::asList);
    }

    @Override
    public CompletableFuture<SaleResponse> createSale(CreateSaleRequest request) {
        return sendJson("POST", "/api/v1/sales", request, SaleResponse.class, true);
    }

    @Override
    public CompletableFuture<SalesPageResponse> listSales(int page, int size, Instant from, Instant to) {
        StringBuilder path = new StringBuilder("/api/v1/sales?page=")
                .append(page)
                .append("&size=")
                .append(size);
        if (from != null) {
            path.append("&from=").append(encodeQueryParameter(from.toString()));
        }
        if (to != null) {
            path.append("&to=").append(encodeQueryParameter(to.toString()));
        }
        return sendJson("GET", path.toString(), null, SalesPageResponse.class, true);
    }

    @Override
    public CompletableFuture<SaleResponse> getSale(Long saleId) {
        return sendJson("GET", "/api/v1/sales/" + saleId, null, SaleResponse.class, true);
    }

    @Override
    public CompletableFuture<List<SaleReturnInfo>> listSaleReturns(Long saleId) {
        return sendJson("GET", "/api/v1/sales/" + saleId + "/returns", null, SaleReturnInfo[].class, true)
                .thenApply(List::of);
    }

    @Override
    public CompletableFuture<SaleReturnInfo> requestSaleReturn(Long saleId, SaleReturnRequest request, String key) {
        return sendJson("POST", "/api/v1/sales/" + saleId + "/returns", request, SaleReturnInfo.class, true,
                java.util.Map.of("Idempotency-Key", key));
    }

    @Override
    public CompletableFuture<SaleReturnInfo> approveSaleReturn(Long returnId, SaleReturnApproval request, String key) {
        return sendJson("POST", "/api/v1/sales/returns/" + returnId + "/approve", request, SaleReturnInfo.class, true,
                java.util.Map.of("Idempotency-Key", key));
    }

    @Override
    public CompletableFuture<SaleReturnInfo> rejectSaleReturn(Long returnId, String reason) {
        return sendJson("POST", "/api/v1/sales/returns/" + returnId + "/reject", java.util.Map.of("reason", reason), SaleReturnInfo.class, true);
    }

    @Override
    public CompletableFuture<SaleReturnInfo.Refund> settleSaleRefund(Long refundId, String reference, String key) {
        return sendJson("POST", "/api/v1/sales/refunds/" + refundId + "/settle", java.util.Map.of("externalReference", reference),
                SaleReturnInfo.Refund.class, true, java.util.Map.of("Idempotency-Key", key));
    }

    @Override
    public CompletableFuture<SaleReturnInfo.Refund> failSaleRefund(Long refundId, String reason) {
        return sendJson("POST", "/api/v1/sales/refunds/" + refundId + "/fail", java.util.Map.of("reason", reason), SaleReturnInfo.Refund.class, true);
    }

    @Override
    public CompletableFuture<SalesSummaryResponse> getSalesSummary(Instant from, Instant to) {
        if (from == null || to == null) {
            return CompletableFuture.failedFuture(new ApiException(
                    400,
                    "INVALID_DATE_RANGE",
                    "Both 'from' and 'to' dates are required for a sales summary."));
        }
        String path = "/api/v1/sales/summary?from=" + encodeQueryParameter(from.toString())
                + "&to=" + encodeQueryParameter(to.toString());
        return sendJson("GET", path, null, SalesSummaryResponse.class, true);
    }

    private static String encodeQueryParameter(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    @Override
    public CompletableFuture<ProductInfo> getProduct(Long productId) {
        return sendJson("GET", "/api/v1/products/" + productId, null, ProductInfo.class, true);
    }

    @Override
    public CompletableFuture<ProductInfo> createProduct(CreateProductRequest request) {
        return sendJson("POST", "/api/v1/products", request, ProductInfo.class, true);
    }

    @Override
    public CompletableFuture<ProductInfo> updateProduct(Long productId, UpdateProductRequest request) {
        return sendJson("PUT", "/api/v1/products/" + productId, request, ProductInfo.class, true);
    }

    @Override
    public CompletableFuture<ProductInfo> deactivateProduct(Long productId) {
        return sendJson("PATCH", "/api/v1/products/" + productId + "/deactivate", null, ProductInfo.class, true);
    }

    @Override
    public CompletableFuture<List<SupplierInfo>> listSuppliers() {
        return sendJson("GET", "/api/v1/suppliers", null, SupplierInfo[].class, true).thenApply(Arrays::asList);
    }

    @Override
    public CompletableFuture<SupplierInfo> getSupplier(Long supplierId) {
        return sendJson("GET", "/api/v1/suppliers/" + supplierId, null, SupplierInfo.class, true);
    }

    @Override
    public CompletableFuture<SupplierInfo> createSupplier(SupplierRequest request) {
        return sendJson("POST", "/api/v1/suppliers", request, SupplierInfo.class, true);
    }

    @Override
    public CompletableFuture<SupplierInfo> updateSupplier(Long supplierId, SupplierRequest request) {
        return sendJson("PUT", "/api/v1/suppliers/" + supplierId, request, SupplierInfo.class, true);
    }

    @Override
    public CompletableFuture<SupplierInfo> setSupplierActive(Long supplierId, boolean active) {
        return sendJson("PATCH", "/api/v1/suppliers/" + supplierId + "/status",
                new SupplierStatusRequest(active), SupplierInfo.class, true);
    }

    @Override
    public CompletableFuture<SupplierPurchasePage> supplierPurchaseHistory(Long supplierId, int page, int size) {
        return sendJson("GET", "/api/v1/suppliers/" + supplierId + "/purchases?page=" + page + "&size=" + size,
                null, SupplierPurchasePage.class, true);
    }

    @Override
    public CompletableFuture<List<SupplierQuoteInfo>> supplierQuotes(Long productId) {
        String path = "/api/v1/supplier-quotes" + (productId == null ? "" : "?productId=" + productId);
        return sendJson("GET", path, null, SupplierQuoteInfo[].class, true).thenApply(Arrays::asList);
    }

    @Override
    public CompletableFuture<SupplierQuoteInfo> createSupplierQuote(SupplierQuoteRequest request) {
        return sendJson("POST", "/api/v1/supplier-quotes", request, SupplierQuoteInfo.class, true);
    }

    @Override
    public CompletableFuture<com.fasterxml.jackson.databind.JsonNode> purchases(String method, String suffix, Object body) {
        return sendJson(method, "/api/v1/purchases" + suffix, body,
                com.fasterxml.jackson.databind.JsonNode.class, true);
    }

    @Override
    public CompletableFuture<JsonNode> uploadPurchaseInvoice(Long purchaseId, Path file) {
        final byte[] data;
        try {
            if (file == null || !Files.isRegularFile(file)) {
                return CompletableFuture.failedFuture(new IllegalArgumentException("Choose an invoice file."));
            }
            long size = Files.size(file);
            if (size < 1 || size > 20L * 1024 * 1024) {
                return CompletableFuture.failedFuture(new IllegalArgumentException("Invoice file must be between 1 byte and 20 MB."));
            }
            data = Files.readAllBytes(file);
        } catch (IOException error) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Could not read the invoice file."));
        }
        String filename = file.getFileName().toString().replaceAll("[^A-Za-z0-9._ -]", "_");
        if (filename.isBlank() || filename.contains("..")) filename = "invoice.pdf";
        String contentType = filename.toLowerCase(java.util.Locale.ROOT).endsWith(".pdf") ? "application/pdf"
                : filename.toLowerCase(java.util.Locale.ROOT).endsWith(".png") ? "image/png" : "image/jpeg";
        String boundary = "SmartStock-" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream(data.length + 512);
        try {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
                    + filename + "\"\r\nContent-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
            body.write(data);
            body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        } catch (IOException impossible) {
            return CompletableFuture.failedFuture(impossible);
        }
        Optional<Session> active = activeSession();
        if (active.isEmpty()) return CompletableFuture.failedFuture(
                new ApiException(401, "SESSION_REQUIRED", "Please sign in to continue."));
        HttpRequest request = HttpRequest.newBuilder(config.backendBaseUri()
                        .resolve("/api/v1/purchases/" + purchaseId + "/invoice"))
                .timeout(Duration.ofSeconds(30))
                .header("Accept", "application/json")
                .header("Authorization", "Bearer " + active.get().accessToken())
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build();
        return httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 401) { logout(); unauthorizedHandler.run(); }
                    if (response.statusCode() < 200 || response.statusCode() >= 300)
                        throw new CompletionException(createApiException(response));
                    try { return objectMapper.readTree(response.body()); }
                    catch (JsonProcessingException error) {
                        throw new CompletionException(new ApiException(502, "INVALID_BACKEND_RESPONSE",
                                "The backend returned an invalid invoice upload response."));
                    }
                });
    }

    @Override
    public CompletableFuture<com.fasterxml.jackson.databind.JsonNode> festivalEvents(String method, String suffix, Object body) {
        return sendJson(method, "/api/v1/festival-events" + suffix, body,
                com.fasterxml.jackson.databind.JsonNode.class, true);
    }

    @Override
    public CompletableFuture<com.fasterxml.jackson.databind.JsonNode> marketPrices(String method, String suffix, Object body) {
        return sendJson(method, "/api/v1/market-prices" + suffix, body,
                com.fasterxml.jackson.databind.JsonNode.class, true);
    }

    @Override
    public CompletableFuture<ProductInfo> mapProductMarketCommodity(Long productId, String commodity) {
        return sendJson("PUT", "/api/v1/products/" + productId + "/market-commodity",
                java.util.Collections.singletonMap("commodity", commodity == null || commodity.isBlank() ? null : commodity.trim()),
                ProductInfo.class, true);
    }

    @Override
    public CompletableFuture<NotificationPage> listNotifications(int page, int size, String type,
            String severity, Boolean read, Boolean resolved, String search) {
        StringBuilder path = new StringBuilder("/api/v1/notifications?page=").append(page).append("&size=").append(size);
        appendQuery(path, "type", type);
        appendQuery(path, "severity", severity);
        if (read != null) appendQuery(path, "read", read.toString());
        if (resolved != null) appendQuery(path, "resolved", resolved.toString());
        appendQuery(path, "search", search);
        return sendJson("GET", path.toString(), null, NotificationPage.class, true);
    }

    @Override
    public CompletableFuture<NotificationInfo> getNotification(Long id) {
        return sendJson("GET", "/api/v1/notifications/" + id, null, NotificationInfo.class, true);
    }

    @Override
    public CompletableFuture<NotificationSummary> notificationSummary() {
        return sendJson("GET", "/api/v1/notifications/summary", null, NotificationSummary.class, true);
    }

    @Override
    public CompletableFuture<NotificationInfo> markNotificationRead(Long id) {
        return sendJson("POST", "/api/v1/notifications/" + id + "/read", null, NotificationInfo.class, true);
    }

    @Override
    public CompletableFuture<Integer> markAllNotificationsRead() {
        return sendJson("POST", "/api/v1/notifications/read-all", null, CountResponse.class, true)
                .thenApply(CountResponse::updatedCount);
    }

    @Override
    public CompletableFuture<NotificationInfo> resolveNotification(Long id) {
        return sendJson("POST", "/api/v1/notifications/" + id + "/resolve", null, NotificationInfo.class, true);
    }

    @Override
    public CompletableFuture<Integer> resolveAllNotifications() {
        return sendJson("POST", "/api/v1/notifications/resolve-all", null, ResolveCountResponse.class, true)
                .thenApply(ResolveCountResponse::resolvedCount);
    }

    private static void appendQuery(StringBuilder path, String key, String value) {
        if (value != null && !value.isBlank()) {
            path.append('&').append(key).append('=').append(URLEncoder.encode(value.trim(), StandardCharsets.UTF_8));
        }
    }

    private record CountResponse(int updatedCount) { }
    private record ResolveCountResponse(int resolvedCount) { }

    private record SupplierStatusRequest(boolean active) { }

    @Override
    public CompletableFuture<SaleInfo> createSale(SaleRequest request) {
        return sendJson("POST", "/api/v1/sales", request, SaleInfo.class, true);
    }

    @Override
    public CompletableFuture<SalesPage> listSales(int page, int size) {
        return sendJson("GET", "/api/v1/sales?page=" + page + "&size=" + size,
                null, SalesPage.class, true);
    }

    @Override
    public CompletableFuture<ReportsInfo> reports(Instant from, Instant to) {
        String encodedFrom = URLEncoder.encode(from.toString(), StandardCharsets.UTF_8);
        String encodedTo = URLEncoder.encode(to.toString(), StandardCharsets.UTF_8);
        return sendJson("GET", "/api/v1/reports?from=" + encodedFrom + "&to=" + encodedTo,
                null, ReportsInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> createPurchase(PurchaseRequest request) {
        return sendJson("POST", "/api/v1/purchases", request, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchasePage> listPurchases(int page, int size, String search,
            String status, String paymentStatus, Instant from, Instant to, String sort) {
        StringBuilder path = new StringBuilder("/api/v1/purchases?page=").append(page)
                .append("&size=").append(size);
        appendQuery(path, "search", search);
        appendQuery(path, "status", status);
        appendQuery(path, "paymentStatus", paymentStatus);
        if (from != null) appendQuery(path, "from", from.toString());
        if (to != null) appendQuery(path, "to", to.toString());
        appendQuery(path, "sort", sort);
        return sendJson("GET", path.toString(), null, PurchasePage.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> getPurchase(Long purchaseId) {
        return sendJson("GET", "/api/v1/purchases/" + purchaseId, null, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> updatePurchaseDraft(Long purchaseId, PurchaseRequest request) {
        return sendJson("PUT", "/api/v1/purchases/" + purchaseId, request, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> orderPurchase(Long purchaseId) {
        return sendJson("POST", "/api/v1/purchases/" + purchaseId + "/order", null, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> receivePurchase(Long purchaseId, ReceivePurchaseRequest request) {
        return sendJson("POST", "/api/v1/purchases/" + purchaseId + "/receive", request, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> cancelPurchase(Long purchaseId) {
        return sendJson("POST", "/api/v1/purchases/" + purchaseId + "/cancel", null, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<PurchaseInfo> updatePurchasePayment(Long purchaseId,
            UpdatePurchasePaymentRequest request) {
        return sendJson("PATCH", "/api/v1/purchases/" + purchaseId + "/payment", request, PurchaseInfo.class, true);
    }

    @Override
    public CompletableFuture<List<StockMovementInfo>> listStockMovements(Long productId) {
        return sendJson(
                        "GET",
                        "/api/v1/inventory/products/" + productId + "/movements",
                        null,
                        StockMovementInfo[].class,
                        true)
                .thenApply(Arrays::asList);
    }

    @Override
    public CompletableFuture<StockMovementInfo> adjustStock(Long productId, StockAdjustmentRequest request) {
        return sendJson(
                "POST",
                "/api/v1/inventory/products/" + productId + "/adjustments",
                request,
                StockMovementInfo.class,
                true);
    }

    @Override
    public CompletableFuture<AiDtos.StatusResponse> aiStatus() {
        return sendJson("GET", "/api/v1/ai/status", null, AiDtos.StatusResponse.class, true);
    }

    @Override
    public CompletableFuture<AiDtos.InventoryInsightsResponse> aiInventoryInsights() {
        return sendJson(
                "GET",
                "/api/v1/ai/inventory-insights",
                null,
                AiDtos.InventoryInsightsResponse.class,
                true);
    }

    @Override
    public CompletableFuture<AiDtos.DemandForecastResponse> aiDemandForecast(
            AiDtos.DemandForecastRequest request) {
        return sendJson(
                "POST",
                "/api/v1/ai/demand-forecast",
                request,
                AiDtos.DemandForecastResponse.class,
                true);
    }

    @Override
    public CompletableFuture<AiDtos.ProcurementRecommendationsResponse> aiProcurementRecommendations(
            AiDtos.ProcurementRecommendationsRequest request) {
        return sendJson(
                "POST",
                "/api/v1/ai/procurement-recommendations",
                request,
                AiDtos.ProcurementRecommendationsResponse.class,
                true);
    }

    @Override
    public CompletableFuture<ShopProfileResponse> getShopProfile() {
        return sendJson("GET", "/api/v1/auth/profile", null, ShopProfileResponse.class, true);
    }

    @Override
    public CompletableFuture<ShopProfileResponse> updateShopProfile(UpdateProfileRequest request) {
        return sendJson("PUT", "/api/v1/auth/profile", request, ShopProfileResponse.class, true);
    }

    @Override
    public Optional<ShopProfile> currentProfile() {
        return activeSession().map(Session::profile);
    }

    @Override
    public void logout() {
        session = null;
    }

    @Override
    public void setUnauthorizedHandler(Runnable handler) {
        unauthorizedHandler = handler == null ? () -> { } : handler;
    }

    private <T> CompletableFuture<T> sendJson(
            String method,
            String path,
            Object requestBody,
            Class<T> responseType,
            boolean authenticated) {
        return sendJson(method, path, requestBody, responseType, authenticated, java.util.Map.of());
    }

    private <T> CompletableFuture<T> sendJson(
            String method, String path, Object requestBody, Class<T> responseType, boolean authenticated,
            java.util.Map<String, String> extraHeaders) {
        HttpRequest.Builder request = HttpRequest.newBuilder(config.backendBaseUri().resolve(path))
                .timeout(REQUEST_TIMEOUT)
                .header("Accept", "application/json");
        if (authenticated) {
            Optional<Session> activeSession = activeSession();
            if (activeSession.isEmpty()) {
                return CompletableFuture.failedFuture(
                        new ApiException(401, "SESSION_REQUIRED", "Please sign in to continue."));
            }
            request.header("Authorization", "Bearer " + activeSession.get().accessToken());
        }
        extraHeaders.forEach(request::header);

        if (requestBody == null) {
            request.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            try {
                request.header("Content-Type", "application/json")
                        .method(method, HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestBody)));
            } catch (JsonProcessingException exception) {
                return CompletableFuture.failedFuture(
                        new ApiException(0, "REQUEST_ENCODING_ERROR", "Could not prepare the request."));
            }
        }

        return httpClient.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 401) {
                        logout();
                        unauthorizedHandler.run();
                    }
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw new CompletionException(createApiException(response));
                    }
                    if (response.body() == null || response.body().isBlank()) {
                        return null;
                    }
                    try {
                        return objectMapper.readValue(response.body(), responseType);
                    } catch (JsonProcessingException exception) {
                        throw new CompletionException(
                                new ApiException(502, "INVALID_BACKEND_RESPONSE", "The backend returned an invalid response."));
                    }
                });
    }

    private ShopProfile storeSession(AuthResponse response) {
        if (response.accessToken() == null
                || response.accessToken().isBlank()
                || !"Bearer".equalsIgnoreCase(response.tokenType())
                || response.expiresAt() == null) {
            logout();
            throw new ApiException(502, "INVALID_AUTH_RESPONSE", "The backend returned an invalid sign-in response.");
        }

        Instant expiresAt;
        try {
            expiresAt = Instant.parse(response.expiresAt());
        } catch (DateTimeParseException exception) {
            logout();
            throw new ApiException(502, "INVALID_AUTH_RESPONSE", "The backend returned an invalid sign-in response.");
        }
        if (!expiresAt.isAfter(Instant.now())) {
            logout();
            throw new ApiException(502, "INVALID_AUTH_RESPONSE", "The backend returned an expired sign-in response.");
        }

        ShopProfile profile = new ShopProfile(
                response.ownerId(),
                response.ownerName(),
                response.ownerEmail(),
                response.shopId(),
                response.shopName(),
                response.shopLocation());
        session = new Session(response.accessToken(), expiresAt, profile);
        return profile;
    }

    private ShopSettingsProfile updateSessionProfile(ShopSettingsProfile updated) {
        Session active = session;
        if (active != null && active.profile().ownerId().equals(updated.ownerId())
                && active.profile().shopId().equals(updated.shopId())) {
            ShopProfile profile = new ShopProfile(
                    updated.ownerId(),
                    updated.ownerName(),
                    updated.emailAddress(),
                    updated.shopId(),
                    updated.shopName(),
                    updated.fullAddress());
            session = new Session(active.accessToken(), active.expiresAt(), profile);
        }
        return updated;
    }

    private Optional<Session> activeSession() {
        Session active = session;
        if (active == null) {
            return Optional.empty();
        }
        if (!active.expiresAt().isAfter(Instant.now())) {
            logout();
            unauthorizedHandler.run();
            return Optional.empty();
        }
        return Optional.of(active);
    }

    private ApiException createApiException(HttpResponse<String> response) {
        String message = "The backend could not complete the request.";
        String code = "BACKEND_ERROR";
        try {
            JsonNode error = objectMapper.readTree(response.body());
            if (error.hasNonNull("detail") && !error.get("detail").asText().isBlank()) {
                message = error.get("detail").asText();
            } else if (error.hasNonNull("title") && !error.get("title").asText().isBlank()) {
                message = error.get("title").asText();
            }
            if (error.hasNonNull("code")) {
                code = error.get("code").asText();
            }
        } catch (JsonProcessingException ignored) {
            message = response.statusCode() == 401
                    ? "Email or password is incorrect."
                    : "The backend could not complete the request.";
        }
        return new ApiException(response.statusCode(), code, message);
    }

    private static String describe(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        return message == null || message.isBlank() ? cause.getClass().getSimpleName() : message;
    }

    private record AuthResponse(
            String accessToken,
            String tokenType,
            String expiresAt,
            Long ownerId,
            String ownerName,
            String ownerEmail,
            Long shopId,
            String shopName,
            String shopLocation) {
        @Override
        public String toString() {
            return "AuthResponse[accessToken=[REDACTED], tokenType=" + tokenType + ", expiresAt=" + expiresAt + "]";
        }
    }

    private record CurrentUserResponse(
            Long ownerId,
            String ownerName,
            String ownerEmail,
            Long shopId,
            String shopName,
            String shopLocation) {
    }

    private record Session(String accessToken, Instant expiresAt, ShopProfile profile) {
        @Override
        public String toString() {
            return "Session[accessToken=[REDACTED], expiresAt=" + expiresAt + ", profile=" + profile + "]";
        }
    }
}
