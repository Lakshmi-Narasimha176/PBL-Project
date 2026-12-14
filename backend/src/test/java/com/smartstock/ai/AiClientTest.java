package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AiClientTest {
    private HttpServer testServer;
    private int port;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() throws IOException {
        objectMapper = new ObjectMapper();
        testServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        testServer.start();
        port = testServer.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        if (testServer != null) {
            testServer.stop(0);
        }
    }

    @Test
    void successfulGetReturnsParsedResponse() {
        testServer.createContext("/api/v1/ai/status", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                byte[] bytes = """
                        {"status":"ok","supported_capabilities":["inventory-insights","demand-forecast"]}
                        """.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        });

        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2));
        AiDtos.StatusResponse response = client.get("/api/v1/ai/status", AiDtos.StatusResponse.class);

        assertNotNull(response);
        assertEquals("ok", response.status());
        assertEquals(List.of("inventory-insights", "demand-forecast"), response.supportedCapabilities());
    }

    @Test
    void serverErrorThrowsAiUnavailableException() {
        testServer.createContext("/api/v1/ai/fail", exchange -> {
            byte[] bytes = "Internal Server Error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2));
        AiIntegrationException thrown = assertThrows(
                AiIntegrationException.class,
                () -> client.get("/api/v1/ai/fail", Map.class));
        assertTrue(thrown.getMessage().contains("unavailable"));
    }

    @Test
    void badRequestThrowsAiRejectedException() {
        testServer.createContext("/api/v1/ai/bad", exchange -> {
            byte[] bytes = "Bad Request".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(422, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });

        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2));
        AiIntegrationException thrown = assertThrows(
                AiIntegrationException.class,
                () -> client.post("/api/v1/ai/bad", Map.of("key", "val"), Map.class));
        assertTrue(thrown.getMessage().contains("rejected"));
    }

    @Test
    void unreachableServerThrowsUnavailableOrTimedOutException() {
        testServer.stop(0);
        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofMillis(500));
        AiIntegrationException thrown = assertThrows(
                AiIntegrationException.class,
                () -> client.get("/api/v1/ai/status", Map.class));
        assertTrue(thrown.getMessage().contains("unavailable or timed out"));
    }

    @Test
    void invalidUrlThrowsIllegalArgumentException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new AiClient(objectMapper, "not-a-valid-url", Duration.ofSeconds(2)));
    }

    @Test
    void sendsSharedBearerTokenAndSurfacesAuthFailureClearly() {
        java.util.concurrent.atomic.AtomicReference<String> seenAuth = new java.util.concurrent.atomic.AtomicReference<>();
        testServer.createContext("/api/v1/ai/status", exchange -> {
            seenAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if ("Bearer secret-token".equals(seenAuth.get())) {
                byte[] bytes = "{\"status\":\"ok\",\"supported_capabilities\":[\"inventory-insights\"]}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            } else {
                byte[] bytes = "{\"detail\":\"A valid internal service token is required.\"}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(401, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            }
        });

        AiClient validClient = new AiClient(
                objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2), "secret-token");
        AiDtos.StatusResponse ok = validClient.get("/api/v1/ai/status", AiDtos.StatusResponse.class);
        assertEquals("ok", ok.status());
        assertEquals("Bearer secret-token", seenAuth.get());

        AiClient invalidClient = new AiClient(
                objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2), "wrong-token");
        AiIntegrationException authFailure = assertThrows(
                AiIntegrationException.class,
                () -> invalidClient.get("/api/v1/ai/status", AiDtos.StatusResponse.class));
        assertTrue(authFailure.getMessage().contains("AI_SERVICE_TOKEN"));
    }
}
