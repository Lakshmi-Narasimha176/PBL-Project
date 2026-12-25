package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sun.net.httpserver.HttpServer;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.net.InetSocketAddress;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class MarketPriceServiceTest {
    private HttpServer provider;
    private MarketPriceRepository prices;
    private ShopOwnerRepository owners;

    @BeforeEach
    void startProvider() throws Exception {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/resource/9ef84268-d588-465a-a308-a864a43d0070", exchange -> {
            byte[] body = "provider unavailable".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(503, body.length);
            try (var response = exchange.getResponseBody()) { response.write(body); }
        });
        provider.start();
        prices = Mockito.mock(MarketPriceRepository.class);
        owners = Mockito.mock(ShopOwnerRepository.class);
    }

    @AfterEach
    void stopProvider() {
        if (provider != null) provider.stop(0);
    }

    @Test
    void agmarknetOutageGivesActionableManualFallbackWithoutWritingRecords() {
        MarketPriceService service = new MarketPriceService(prices, owners, "test-key",
                "http://127.0.0.1:" + provider.getAddress().getPort());

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.syncAgmarknet(new ShopOwnerPrincipal(1L, 2L), "Karnataka", "Bengaluru", "Tomato"));

        assertEquals("AGMARKNET is temporarily unavailable. Manual entry and CSV import remain available.",
                failure.getMessage());
        Mockito.verifyNoInteractions(owners, prices);
    }

    @Test
    void missingApiKeyAndAuthErrorsGiveDistinctMessages() throws Exception {
        MarketPriceService unconfigured = new MarketPriceService(prices, owners, "",
                "http://127.0.0.1:" + provider.getAddress().getPort());
        IllegalStateException missing = assertThrows(IllegalStateException.class,
                () -> unconfigured.syncAgmarknet(new ShopOwnerPrincipal(1L, 2L), "Karnataka", "Bengaluru", "Tomato"));
        assertEquals("Set DATA_GOV_IN_API_KEY to enable official AGMARKNET synchronization.", missing.getMessage());

        HttpServer authServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        authServer.createContext("/resource/9ef84268-d588-465a-a308-a864a43d0070", exchange -> {
            byte[] body = "{\"status\":\"error\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(403, body.length);
            try (var response = exchange.getResponseBody()) { response.write(body); }
        });
        authServer.start();
        try {
            MarketPriceService forbidden = new MarketPriceService(prices, owners, "test-key",
                    "http://127.0.0.1:" + authServer.getAddress().getPort());
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> forbidden.syncAgmarknet(new ShopOwnerPrincipal(1L, 2L), "Karnataka", "Bengaluru", "Tomato"));
            assertEquals("AGMARKNET rejected access (HTTP 403). Verify DATA_GOV_IN_API_KEY and confirm that this resource's API is activated.",
                    failure.getMessage());
        } finally {
            authServer.stop(0);
        }
    }
}
