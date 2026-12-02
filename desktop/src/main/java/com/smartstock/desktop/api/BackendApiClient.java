package com.smartstock.desktop.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.smartstock.desktop.config.ApplicationConfig;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.io.IOException;
import java.time.format.DateTimeParseException;
import java.time.Duration;
import java.time.Instant;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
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

    public BackendApiClient(HttpClient httpClient, ApplicationConfig config) {
        this(httpClient, config, new ObjectMapper());
    }

    BackendApiClient(HttpClient httpClient, ApplicationConfig config, ObjectMapper objectMapper) {
        this.httpClient = httpClient;
        this.config = config;
        this.objectMapper = objectMapper;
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
    public Optional<ShopProfile> currentProfile() {
        return activeSession().map(Session::profile);
    }

    @Override
    public void logout() {
        session = null;
    }

    private <T> CompletableFuture<T> sendJson(
            String method,
            String path,
            Object requestBody,
            Class<T> responseType,
            boolean authenticated) {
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
                    }
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        throw new CompletionException(createApiException(response));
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

    private Optional<Session> activeSession() {
        Session active = session;
        if (active == null) {
            return Optional.empty();
        }
        if (!active.expiresAt().isAfter(Instant.now())) {
            logout();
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
