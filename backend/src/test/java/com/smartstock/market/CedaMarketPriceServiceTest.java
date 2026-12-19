package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.Shop;
import com.smartstock.repositories.MarketPriceRepository;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

class CedaMarketPriceServiceTest {
    private HttpServer provider;
    private MarketPriceRepository prices;
    private final AtomicReference<String> bearer = new AtomicReference<>();
    private final AtomicReference<String> queryBody = new AtomicReference<>();
    private final AtomicReference<String> priceRows = new AtomicReference<>();
    private final AtomicReference<String> commodityRows = new AtomicReference<>("{\"commodities\":[{\"id\":4,\"name\":\"Onion\"}]}");
    private final AtomicReference<String> geographyRows = new AtomicReference<>("{\"geographies\":[{\"state_id\":29,\"state_name\":\"Karnataka\",\"districts\":[{\"district_id\":104,\"district_name\":\"Bengaluru Urban\"}]}]}");

    @BeforeEach
    void startProvider() throws Exception {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/v1/agmarknet/commodities", exchange -> respond(exchange, commodityRows.get(), false));
        provider.createContext("/v1/agmarknet/geographies", exchange -> respond(exchange, geographyRows.get(), false));
        provider.createContext("/v1/agmarknet/prices", exchange -> {
            bearer.set(exchange.getRequestHeaders().getFirst("Authorization"));
            queryBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, priceRows.get() == null ? "{\"data\":[{\"date\":\"" + LocalDate.now().minusDays(1)
                    + "\",\"commodity_id\":4,\"census_state_id\":29,\"census_district_id\":104,"
                    + "\"market_id\":77,\"min_price\":2300,\"max_price\":2700,\"modal_price\":2500}]}"
                    : priceRows.get(), false);
        });
        provider.start();
        prices = Mockito.mock(MarketPriceRepository.class);
        when(prices.existsEquivalentObservation(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(false);
        when(prices.save(any(MarketPrice.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @AfterEach
    void stopProvider() { if (provider != null) provider.stop(0); }

    @Test
    void importsDatedDistrictMarketPricesUsingBearerAuthAndProviderIds() {
        Shop shop = new Shop("Fixture shop", "address");
        ReflectionTestUtils.setField(shop, "id", 51L);
        shop.setState("Karnataka");
        shop.setCity("Bengaluru");
        CedaMarketPriceService service = new CedaMarketPriceService(prices, "fixture-token",
                "http://127.0.0.1:" + provider.getAddress().getPort() + "/v1", 30);

        CedaMarketPriceService.SyncResult result = service.sync(shop, List.of("Onion"));

        assertTrue(result.configured());
        assertEquals(1, result.imported());
        assertEquals(LocalDate.now().minusDays(1), result.latestSourceDate());
        assertEquals("Bearer fixture-token", bearer.get());
        assertTrue(queryBody.get().contains("\"commodity_id\":4"));
        assertTrue(queryBody.get().contains("\"state_id\":29"));
        assertTrue(queryBody.get().contains("104"));
        ArgumentCaptor<MarketPrice> saved = ArgumentCaptor.forClass(MarketPrice.class);
        verify(prices).save(saved.capture());
        assertEquals("CEDA Agri Market Data (AGMARKNET)", saved.getValue().getSource());
        assertEquals("quintal", saved.getValue().getUnit());
        assertEquals(new BigDecimal("2500"), saved.getValue().getPrice());
        assertEquals(new BigDecimal("25.0000"), saved.getValue().getNormalizedPrice());
        assertEquals("kg", saved.getValue().getNormalizedUnit());
        assertTrue(saved.getValue().getSourceRecordId().startsWith("ceda:77:"));
        assertEquals("CEDA market 77", saved.getValue().getMarketName());
    }

    @Test
    void importsCurrentCedaOutputEnvelopeAndFlatCensusGeography() {
        commodityRows.set("{\"output\":{\"type\":\"success\",\"data\":[{\"commodity_id\":4,\"commodity_name\":\"Onion\"}]}}");
        geographyRows.set("{\"output\":{\"type\":\"success\",\"data\":[{\"census_state_id\":29,\"census_state_name\":\"Karnataka\",\"census_district_id\":104,\"census_district_name\":\"Bengaluru Urban\"}]}}");
        String providerDate = LocalDate.now().minusDays(1).format(java.time.format.DateTimeFormatter.ofPattern("M/d/uuuu"));
        priceRows.set("{\"output\":{\"type\":\"success\",\"data\":[{\"date\":\"" + providerDate
                + "\",\"commodity_id\":4,\"census_state_id\":29,\"census_district_id\":104,\"market_id\":77,\"modal_price\":2500}]}}");
        Shop shop = new Shop("Fixture shop", "address");
        shop.setState("Karnataka");
        shop.setCity("Bengaluru");
        CedaMarketPriceService service = new CedaMarketPriceService(prices, "fixture-token",
                "http://127.0.0.1:" + provider.getAddress().getPort() + "/v1", 30);

        CedaMarketPriceService.SyncResult result = service.sync(shop, List.of("Onion"));

        assertTrue(result.complete());
        assertEquals(1, result.imported());
        assertEquals(LocalDate.now().minusDays(1), result.latestSourceDate());
    }

    @Test
    void cedaIsSkippedWithoutCredential() {
        CedaMarketPriceService service = new CedaMarketPriceService(prices, "", "http://127.0.0.1", 30);
        CedaMarketPriceService.SyncResult result = service.sync(new Shop("shop", "address"), List.of("Onion"));
        assertEquals(false, result.configured());
        assertEquals(0, result.imported());
        assertTrue(result.detail().contains("CEDA_API_TOKEN"));
    }

    @Test
    void rejectsRowsOutsideTheRequestedGeographyAndDeduplicatesValidRows() {
        priceRows.set("{\"data\":["
                + "{\"date\":\"" + LocalDate.now().minusDays(1) + "\",\"commodity_id\":4,\"census_state_id\":29,\"census_district_id\":999,\"modal_price\":2500},"
                + "{\"date\":\"" + LocalDate.now().plusDays(3) + "\",\"commodity_id\":4,\"census_state_id\":29,\"census_district_id\":104,\"modal_price\":2500},"
                + "{\"date\":\"" + LocalDate.now().minusDays(1) + "\",\"commodity_id\":4,\"census_state_id\":29,\"census_district_id\":104,\"market_id\":77,\"modal_price\":2500}]} ");
        when(prices.existsEquivalentObservation(any(), any(), any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(true);
        Shop shop = new Shop("Fixture shop", "address");
        shop.setState("Karnataka");
        shop.setCity("Bengaluru");

        CedaMarketPriceService service = new CedaMarketPriceService(prices, "fixture-token",
                "http://127.0.0.1:" + provider.getAddress().getPort() + "/v1", 30);
        CedaMarketPriceService.SyncResult result = service.sync(shop, List.of("Onion"));

        assertEquals(0, result.imported());
        assertEquals(2, result.rejected());
        verify(prices, Mockito.never()).save(any(MarketPrice.class));
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body, boolean unused) throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        try (var output = exchange.getResponseBody()) { output.write(bytes); }
    }
}
