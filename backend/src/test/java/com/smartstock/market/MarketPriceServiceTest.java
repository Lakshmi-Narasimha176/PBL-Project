package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    private int providerStatus = 503;
    private String requestedPath;

    @BeforeEach
    void startProvider() throws Exception {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/", exchange -> {
            requestedPath = exchange.getRequestURI().getPath();
            byte[] body = "provider unavailable".getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(providerStatus, body.length);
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

        assertEquals("AGMARKNET request failed (HTTP 503). Check the provider status and configured resource ID.",
                failure.getMessage());
        Mockito.verifyNoInteractions(owners, prices);
    }

    @Test
    void reportsCredentialOrResourceActivationFailureAndUsesConfiguredResourceId() {
        providerStatus = 403;
        MarketPriceService service = new MarketPriceService(prices, owners, "test-key",
                "http://127.0.0.1:" + provider.getAddress().getPort(), "authorized-resource");
        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.syncAgmarknet(new ShopOwnerPrincipal(1L, 2L), "Karnataka", "Bengaluru", "Tomato"));
        assertTrue(requestedPath.endsWith("/resource/authorized-resource"));
        assertEquals("AGMARKNET request failed (HTTP 403). Check the Data.gov.in API key and whether this resource API has been activated.",
                failure.getMessage());
        Mockito.verifyNoInteractions(owners, prices);
    }
}
