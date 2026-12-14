package com.smartstock.ai;

import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class AiClient {
    private static final Logger log = LoggerFactory.getLogger(AiClient.class);
    private final URI baseUrl;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Duration requestTimeout;
    private final String serviceToken;

    public AiClient(ObjectMapper objectMapper, String baseUrl, Duration requestTimeout) {
        this(objectMapper, baseUrl, requestTimeout, "");
    }

    @Autowired
    public AiClient(
            ObjectMapper objectMapper,
            @Value("${smartstock.ai.base-url:${AI_SERVICE_URL:http://127.0.0.1:8000}}") String baseUrl,
            @Value("${smartstock.ai.request-timeout:${AI_REQUEST_TIMEOUT:8s}}") Duration requestTimeout,
            @Value("${smartstock.ai.service-token:${AI_SERVICE_TOKEN:}}") String serviceToken) {
        this.objectMapper = objectMapper;
        this.baseUrl = validateBaseUrl(baseUrl);
        this.requestTimeout = requestTimeout;
        this.serviceToken = serviceToken == null ? "" : serviceToken.trim();
        this.httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(3))
                .build();
    }

    public <T> T get(String path, Class<T> responseType) {
        HttpRequest.Builder builder = HttpRequest.newBuilder(resolve(path))
                .timeout(requestTimeout)
                .header("Accept", "application/json");
        if (!serviceToken.isEmpty()) {
            builder.header("Authorization", "Bearer " + serviceToken);
        }
        return send(builder.GET().build(), responseType);
    }

    public <T> T post(String path, Object body, Class<T> responseType) {
        String json;
        try {
            json = objectMapper.writeValueAsString(body);
            log.debug("AI client POST to {} (request body omitted)", resolve(path));
        } catch (Exception exception) {
            throw new AiIntegrationException("Could not prepare the AI service request.", exception);
        }
        HttpRequest.Builder builder = HttpRequest.newBuilder(resolve(path))
                .timeout(requestTimeout)
                .header("Accept", "application/json")
                .header("Content-Type", "application/json");
        if (!serviceToken.isEmpty()) {
            builder.header("Authorization", "Bearer " + serviceToken);
        }
        return send(builder.POST(HttpRequest.BodyPublishers.ofString(json)).build(), responseType);
    }

    private <T> T send(HttpRequest request, Class<T> responseType) {
        try {
            HttpResponse<String> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() >= 500) {
                log.warn("AI service returned HTTP {} at {}", response.statusCode(), request.uri());
                throw new AiIntegrationException("The AI service is unavailable.");
            }
            if (response.statusCode() == 401 || response.statusCode() == 403) {
                log.warn("AI service authentication failed (HTTP {}) at {}", response.statusCode(), request.uri());
                throw new AiIntegrationException(
                        "The AI service rejected authentication (verify AI_SERVICE_TOKEN matches between Spring Boot and FastAPI).");
            }
            if (response.statusCode() == 422) {
                String detail = response.body();
                log.warn("AI service validation failure (HTTP 422) at {}: {}", request.uri(), detail);
                throw new AiIntegrationException(
                        "The AI service rejected the analytical request (validation error). Detail: " + detail);
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                log.warn("AI service unexpected status {} at {}: {}", response.statusCode(), request.uri(), response.body());
                throw new AiIntegrationException("The AI service rejected the analytical request.");
            }
            return objectMapper.readValue(response.body(), responseType);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiIntegrationException("The AI service request was interrupted.", exception);
        } catch (AiIntegrationException exception) {
            throw exception;
        } catch (java.io.IOException exception) {
            log.warn("AI service unreachable or timed out at {}: {}", request.uri(), exception.getMessage());
            throw new AiIntegrationException("The AI service is unavailable or timed out.", exception);
        } catch (Exception exception) {
            log.warn("AI service invalid JSON response at {}: {}", request.uri(), exception.getMessage());
            throw new AiIntegrationException("The AI service returned an invalid response.", exception);
        }
    }

    private URI resolve(String path) {
        return baseUrl.resolve(path);
    }

    private static URI validateBaseUrl(String value) {
        URI uri = URI.create(value);
        if (!uri.isAbsolute()
                || uri.getHost() == null
                || uri.getUserInfo() != null
                || uri.getQuery() != null
                || uri.getFragment() != null
                || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))) {
            throw new IllegalArgumentException("smartstock.ai.base-url must be an absolute HTTP(S) URL");
        }
        return uri;
    }
}
