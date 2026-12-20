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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.Executors;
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
        testServer.setExecutor(Executors.newCachedThreadPool(task -> {
            Thread worker = new Thread(task, "ai-client-fixture");
            worker.setDaemon(true);
            return worker;
        }));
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
    void aiEndpointRecoversAfterProviderOutageWithoutRecreatingClient() {
        AtomicBoolean unavailable = new AtomicBoolean(true);
        testServer.createContext("/api/v1/ai/status", exchange -> {
            int status = unavailable.get() ? 503 : 200;
            byte[] bytes = unavailable.get()
                    ? "unavailable".getBytes(StandardCharsets.UTF_8)
                    : "{\"status\":\"ok\",\"supported_capabilities\":[\"inventory-insights\"]}"
                            .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
        });
        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(2));

        assertThrows(AiIntegrationException.class,
                () -> client.get("/api/v1/ai/status", AiDtos.StatusResponse.class));
        unavailable.set(false);
        assertEquals("ok", client.get("/api/v1/ai/status", AiDtos.StatusResponse.class).status());
    }

    @Test
    void interruptedRequestPropagatesInterruptionAndRestoresThreadFlag() throws Exception {
        var requestReceived = new java.util.concurrent.CountDownLatch(1);
        var releaseProvider = new java.util.concurrent.CountDownLatch(1);
        testServer.createContext("/api/v1/ai/slow", exchange -> {
            requestReceived.countDown();
            try {
                releaseProvider.await(5, java.util.concurrent.TimeUnit.SECONDS);
                byte[] bytes = "{}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            } finally {
                exchange.close();
            }
        });
        AiClient client = new AiClient(objectMapper, "http://127.0.0.1:" + port, Duration.ofSeconds(10));
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        var interruptPreserved = new java.util.concurrent.atomic.AtomicBoolean();
        Thread requestThread = new Thread(() -> {
            try {
                client.get("/api/v1/ai/slow", Map.class);
            } catch (Throwable thrown) {
                failure.set(thrown);
                interruptPreserved.set(Thread.currentThread().isInterrupted());
            }
        });
        requestThread.start();
        assertTrue(requestReceived.await(2, java.util.concurrent.TimeUnit.SECONDS));
        requestThread.interrupt();
        requestThread.join(2_000);
        releaseProvider.countDown();

        assertTrue(!requestThread.isAlive(), "interrupted client request should stop promptly");
        assertTrue(failure.get() instanceof AiIntegrationException);
        assertTrue(failure.get().getMessage().contains("interrupted"));
        assertTrue(interruptPreserved.get(), "client must restore the interrupted flag");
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
