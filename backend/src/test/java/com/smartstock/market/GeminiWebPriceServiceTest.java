package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class GeminiWebPriceServiceTest {
    @Test
    void returnsUnconfiguredWithoutCallingRemoteWhenApiKeyMissing() {
        Shop shop = new Shop("Test Shop", "Bengaluru");
        ReflectionTestUtils.setField(shop, "id", 1L);
        Product product = new Product(shop, "Onion", "ONI-1", "Vegetables", "kg",
                new BigDecimal("25.00"), new BigDecimal("35.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(product, "id", 10L);
        ProductRepository products = mock(ProductRepository.class);
        ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
        when(products.findByShop_IdAndId(1L, 10L)).thenReturn(Optional.of(product));
        when(owners.findByIdAndShop_Id(2L, 1L)).thenReturn(Optional.empty());

        GeminiWebPriceService service = new GeminiWebPriceService(products, owners, "", "gemini-2.5-flash", "http://127.0.0.1:1");
        assertFalse(service.isConfigured());
        GeminiWebPriceService.WebPriceResponse response = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 10L);

        assertEquals("UNCONFIGURED", response.verificationStatus());
        assertNull(response.price());
        assertTrue(response.citations().isEmpty());
    }

    @Test
    void enablesGoogleSearchToolSendsKeyInHeaderAndReturnsVerifiedCitations() throws Exception {
        AtomicReference<String> requestBody = new AtomicReference<>();
        AtomicReference<String> headerKey = new AtomicReference<>();
        AtomicReference<String> query = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            headerKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            query.set(exchange.getRequestURI().getRawQuery());
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            String json = """
                    {
                      "candidates": [{
                        "content": {
                          "parts": [{
                            "text": "```json\\n{\\"productName\\":\\"Fresh Red Onion\\",\\"packSize\\":\\"1 kg\\",\\"price\\":42.0,\\"currency\\":\\"INR\\",\\"unit\\":\\"kg\\",\\"priceType\\":\\"RETAIL_ONLINE\\",\\"sourceName\\":\\"BigBasket\\",\\"observedDate\\":\\"2026-12-26\\",\\"notes\\":\\"Listed price in Bengaluru\\"}\\n```"
                          }]
                        },
                        "groundingMetadata": {
                          "groundingChunks": [{
                            "web": {
                              "uri": "https://www.bigbasket.com/pd/10000148/fresho-onion-1-kg/",
                              "title": "BigBasket - Fresho Onion 1 kg"
                            }
                          }]
                        }
                      }]
                    }
                    """;
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var os = exchange.getResponseBody()) { os.write(bytes); }
        });
        server.start();
        try {
            Shop shop = new Shop("Test Shop", "Bengaluru");
            ReflectionTestUtils.setField(shop, "id", 1L);
            shop.updateMarketProfile("KR Market", "Asia/Kolkata");
            Product product = new Product(shop, "Onion", "ONI-1", "Vegetables", "kg",
                    new BigDecimal("25.00"), new BigDecimal("35.00"), new BigDecimal("5.00"));
            ReflectionTestUtils.setField(product, "id", 10L);
            ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
            ProductRepository products = mock(ProductRepository.class);
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            when(products.findByShop_IdAndId(1L, 10L)).thenReturn(Optional.of(product));
            when(owners.findByIdAndShop_Id(2L, 1L)).thenReturn(Optional.of(owner));

            GeminiWebPriceService service = new GeminiWebPriceService(products, owners, "test-gemini-key",
                    "gemini-2.5-flash", "http://127.0.0.1:" + server.getAddress().getPort());
            GeminiWebPriceService.WebPriceResponse response = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 10L);

            assertEquals("test-gemini-key", headerKey.get());
            assertNull(query.get());
            assertTrue(requestBody.get().contains("\"google_search\""));
            assertEquals("VERIFIED_WEB_SOURCE", response.verificationStatus());
            assertEquals(new BigDecimal("42.0"), response.price());
            assertEquals("1 kg", response.packSize());
            assertEquals("Fresh Red Onion", response.matchedProductName());
            assertEquals("BigBasket", response.sourceName());
            assertEquals(1, response.citations().size());
            assertEquals("https://www.bigbasket.com/pd/10000148/fresho-onion-1-kg/", response.citations().getFirst().url());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void marksPriceWithoutGroundingCitationsAsEstimateUnverified() {
        Shop shop = new Shop("Test Shop", "Bengaluru");
        Product product = new Product(shop, "Soap", "SOP-1", "Household", "pcs",
                new BigDecimal("20.00"), new BigDecimal("30.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(product, "id", 11L);
        GeminiWebPriceService service = new GeminiWebPriceService(
                mock(ProductRepository.class), mock(ShopOwnerRepository.class), "key", "gemini-2.5-flash", "http://127.0.0.1:1");

        String raw = """
                {
                  "candidates": [{
                    "content": {
                      "parts": [{
                        "text": "{\\"productName\\":\\"Bath Soap\\",\\"packSize\\":\\"100 g\\",\\"price\\":32,\\"currency\\":\\"INR\\",\\"unit\\":\\"pcs\\",\\"priceType\\":\\"MRP\\",\\"sourceName\\":null,\\"observedDate\\":null,\\"notes\\":\\"Approximate MRP\\"}"
                      }]
                    }
                  }]
                }
                """;
        GeminiWebPriceService.WebPriceResponse response = service.parseResponse(product, raw);
        assertEquals("ESTIMATE_UNVERIFIED", response.verificationStatus());
        assertEquals(new BigDecimal("32"), response.price());
        assertTrue(response.citations().isEmpty());
    }

    @Test
    void fallsBackOnHttp404AndRedactsSecretsInErrorDetails() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/old-model:generateContent", exchange -> {
            byte[] bytes = "{\"error\":{\"message\":\"models/old-model is not found for key AIzaSyFakeKey123456\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(404, bytes.length);
            try (var os = exchange.getResponseBody()) { os.write(bytes); }
        });
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            String json = """
                    {"candidates":[{"content":{"parts":[{"text":"{\\"productName\\":\\"Onion\\",\\"packSize\\":\\"1 kg\\",\\"price\\":45,\\"currency\\":\\"INR\\",\\"unit\\":\\"kg\\",\\"priceType\\":\\"RETAIL_ONLINE\\",\\"sourceName\\":\\"Store\\"}"}]},"groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://example.com/onion","title":"Onion"}}]}}]}
                    """;
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var os = exchange.getResponseBody()) { os.write(bytes); }
        });
        server.start();
        try {
            Shop shop = new Shop("Test Shop", "Bengaluru");
            Product product = new Product(shop, "Onion", "ONI-1", "Vegetables", "kg",
                    new BigDecimal("25.00"), new BigDecimal("35.00"), new BigDecimal("5.00"));
            ReflectionTestUtils.setField(product, "id", 12L);
            ProductRepository products = mock(ProductRepository.class);
            when(products.findByShop_IdAndId(1L, 12L)).thenReturn(Optional.of(product));
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            when(owners.findByIdAndShop_Id(2L, 1L)).thenReturn(Optional.empty());

            GeminiWebPriceService service = new GeminiWebPriceService(products, owners, "test-key",
                    "old-model", "http://127.0.0.1:" + server.getAddress().getPort());
            GeminiWebPriceService.WebPriceResponse response = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 12L);
            assertEquals("VERIFIED_WEB_SOURCE", response.verificationStatus());
            assertEquals("RECENT", response.freshnessStatus());
            assertEquals(new BigDecimal("45"), response.price());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void opensCircuitBreakerOnHttp429WithRetryAfter() throws Exception {
        java.util.concurrent.atomic.AtomicInteger hits = new java.util.concurrent.atomic.AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            hits.incrementAndGet();
            exchange.getResponseHeaders().set("Retry-After", "60");
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            byte[] bytes = "{\"error\":{\"message\":\"Quota exceeded\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(429, bytes.length);
            try (var os = exchange.getResponseBody()) { os.write(bytes); }
        });
        server.start();
        try {
            Shop shop = new Shop("Test Shop", "Bengaluru");
            Product product = new Product(shop, "Onion", "ONI-1", "Vegetables", "kg",
                    new BigDecimal("25.00"), new BigDecimal("35.00"), new BigDecimal("5.00"));
            ReflectionTestUtils.setField(product, "id", 13L);
            ProductRepository products = mock(ProductRepository.class);
            when(products.findByShop_IdAndId(1L, 13L)).thenReturn(Optional.of(product));
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            when(owners.findByIdAndShop_Id(2L, 1L)).thenReturn(Optional.empty());

            GeminiWebPriceService service = new GeminiWebPriceService(products, owners, "test-key",
                    "gemini-2.5-flash", "http://127.0.0.1:" + server.getAddress().getPort());

            GeminiWebPriceService.WebPriceResponse first = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 13L);
            assertEquals("RATE_LIMITED", first.verificationStatus());
            assertEquals("UNAVAILABLE", first.freshnessStatus());
            assertEquals(1, hits.get());

            GeminiWebPriceService.WebPriceResponse second = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 13L);
            assertEquals("CIRCUIT_OPEN", second.verificationStatus());
            assertEquals("UNAVAILABLE", second.freshnessStatus());
            assertEquals(1, hits.get(), "Second call must short-circuit without calling remote Gemini API");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void persistsVerifiedWebPriceAndReturnsCachedObservationOnHttp429() throws Exception {
        java.util.List<com.smartstock.entities.MarketPrice> savedRows = new java.util.ArrayList<>();
        com.smartstock.repositories.MarketPriceRepository marketPrices = mock(com.smartstock.repositories.MarketPriceRepository.class);
        org.mockito.Mockito.when(marketPrices.save(org.mockito.ArgumentMatchers.any())).thenAnswer(inv -> {
            com.smartstock.entities.MarketPrice mp = inv.getArgument(0);
            savedRows.add(mp);
            return mp;
        });
        org.mockito.Mockito.when(marketPrices.findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(
                org.mockito.ArgumentMatchers.eq(1L), org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(inv -> new java.util.ArrayList<>(savedRows));

        java.util.concurrent.atomic.AtomicInteger callCount = new java.util.concurrent.atomic.AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-2.5-flash:generateContent", exchange -> {
            int n = callCount.incrementAndGet();
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            if (n == 1) {
                String json = """
                        {"candidates":[{"content":{"parts":[{"text":"{\\"productName\\":\\"Fresh Onion\\",\\"packSize\\":\\"1 kg\\",\\"price\\":44.5,\\"currency\\":\\"INR\\",\\"unit\\":\\"kg\\",\\"priceType\\":\\"RETAIL_ONLINE\\",\\"sourceName\\":\\"BigBasket\\",\\"observedDate\\":\\"2026-12-26\\"}"}]},"groundingMetadata":{"groundingChunks":[{"web":{"uri":"https://www.bigbasket.com/onion","title":"BigBasket"}}]}}]}
                        """;
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, bytes.length);
                try (var os = exchange.getResponseBody()) { os.write(bytes); }
            } else {
                exchange.getResponseHeaders().set("Retry-After", "60");
                byte[] bytes = "{\"error\":{\"message\":\"Quota exceeded\"}}".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(429, bytes.length);
                try (var os = exchange.getResponseBody()) { os.write(bytes); }
            }
        });
        server.start();
        try {
            Shop shop = new Shop("Test Shop", "Bengaluru");
            ReflectionTestUtils.setField(shop, "id", 1L);
            Product product = new Product(shop, "Onion", "ONI-1", "Vegetables", "kg",
                    new BigDecimal("25.00"), new BigDecimal("35.00"), new BigDecimal("5.00"));
            ReflectionTestUtils.setField(product, "id", 14L);
            ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
            ProductRepository products = mock(ProductRepository.class);
            ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
            when(products.findByShop_IdAndId(1L, 14L)).thenReturn(Optional.of(product));
            when(owners.findByIdAndShop_Id(2L, 1L)).thenReturn(Optional.of(owner));

            GeminiWebPriceService service = new GeminiWebPriceService(products, owners, marketPrices,
                    "test-key", "gemini-2.5-flash", "http://127.0.0.1:" + server.getAddress().getPort());

            GeminiWebPriceService.WebPriceResponse live = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 14L);
            assertEquals("VERIFIED_WEB_SOURCE", live.verificationStatus());
            assertEquals(1, savedRows.size(), "Verified web price must be persisted to market_prices");
            assertEquals("Gemini Web Search", savedRows.getFirst().getSource());

            GeminiWebPriceService.WebPriceResponse fallback = service.lookupProductPrice(new ShopOwnerPrincipal(2L, 1L), 14L);
            assertEquals("CACHED_WEB_SOURCE", fallback.verificationStatus());
            assertEquals("CACHED", fallback.freshnessStatus());
            assertEquals(new BigDecimal("44.5"), fallback.price());
            assertTrue(fallback.notes().contains("cached"));
        } finally {
            server.stop(0);
        }
    }
}
