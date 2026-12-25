package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.ai.AiClient;
import com.smartstock.ai.AiIntegrationException;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.MarketBulletin;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.MarketPricePrediction;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.MarketBulletinRepository;
import com.smartstock.repositories.MarketPricePredictionRepository;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.MarketSyncLogRepository;
import com.smartstock.repositories.NotificationRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MarketIntelligenceServiceTest {
    private static final ShopOwnerPrincipal PRINCIPAL = new ShopOwnerPrincipal(10L, 100L);

    @Mock private MarketPriceRepository prices;
    @Mock private MarketBulletinRepository bulletins;
    @Mock private MarketPricePredictionRepository predictions;
    @Mock private MarketSyncLogRepository syncLogs;
    @Mock private ProductRepository products;
    @Mock private ShopOwnerRepository owners;
    @Mock private FestivalEventRepository festivals;
    @Mock private NotificationRepository notifications;
    @Mock private AiClient aiClient;

    private HttpServer mockExternalServer;
    private Shop shop;
    private ShopOwner owner;
    private MarketPriceService marketPriceService;
    private MarketIntelligenceService intelligenceService;

    @BeforeEach
    void setUp() throws Exception {
        mockExternalServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = mockExternalServer.getAddress().getPort();
        String baseUrl = "http://127.0.0.1:" + port;

        // 1. Mock AGMARKNET with dd/MM/yyyy arrival_date, min_price, max_price, arrivals_in_qtl
        mockExternalServer.createContext("/resource/9ef84268-d588-465a-a308-a864a43d0070", exchange -> {
            String json = """
                    {"records":[
                      {"commodity":"Tomato","market":"KR Market","modal_price":"2400",
                       "min_price":"2000","max_price":"2800","arrivals_in_qtl":"320",
                       "arrival_date":"14/12/2026"}
                    ]}
                    """;
            respondJson(exchange, 200, json);
        });
        // 2. Mock secondary wholesale feed
        mockExternalServer.createContext("/secondary", exchange -> {
            String json = """
                    {"records":[
                      {"commodity":"Onion","market_area":"Bengaluru","market_name":"Yeshwanthpur APMC",
                       "price":32.5,"unit":"kg","price_date":"2026-12-14","source":"Secondary Wholesale Feed"}
                    ]}
                    """;
            respondJson(exchange, 200, json);
        });
        // 3. Mock packaged grocery feed
        mockExternalServer.createContext("/packaged", exchange -> {
            String json = """
                    {"records":[
                      {"commodity":"Tata Salt 1kg","market_area":"Bengaluru","market_name":"Distributor Feed",
                       "price":26.0,"unit":"pack","price_date":"2026-12-14","source":"Packaged Grocery Feed",
                       "brand":"Tata","pack_size":"1 kg"}
                    ]}
                    """;
            respondJson(exchange, 200, json);
        });
        // 4. Mock Open Food Facts catalog search
        mockExternalServer.createContext("/cgi/search.pl", exchange -> {
            String json = """
                    {"products":[{"brands":"Aashirvaad","quantity":"5 kg"}]}
                    """;
            respondJson(exchange, 200, json);
        });
        // 5. Mock OpenStreetMap Nominatim nearby wholesale market discovery
        mockExternalServer.createContext("/search", exchange -> {
            String json = """
                    [{"name":"Yeshwanthpur Regulated Market"},{"name":"KR Wholesale Mandi"}]
                    """;
            respondJson(exchange, 200, json);
        });
        mockExternalServer.start();

        shop = new Shop("Smart Kirana", "MG Road");
        ReflectionTestUtils.setField(shop, "id", 100L);
        shop.setCity("Bengaluru");
        shop.setState("Karnataka");
        shop.updateMarketProfile("Bengaluru", "Asia/Kolkata");
        owner = new ShopOwner(shop, "Owner", "owner@example.com", "hash");
        ReflectionTestUtils.setField(owner, "id", 10L);

        when(owners.findByIdAndShop_Id(10L, 100L)).thenReturn(Optional.of(owner));
        when(owners.findAll()).thenReturn(List.of(owner));
        when(prices.save(any(MarketPrice.class))).thenAnswer(inv -> inv.getArgument(0));
        when(bulletins.save(any(MarketBulletin.class))).thenAnswer(inv -> inv.getArgument(0));
        when(predictions.save(any(MarketPricePrediction.class))).thenAnswer(inv -> inv.getArgument(0));
        when(syncLogs.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(notifications.save(any())).thenAnswer(inv -> inv.getArgument(0));

        marketPriceService = new MarketPriceService(prices, owners, "test-gov-key", baseUrl);
        intelligenceService = new MarketIntelligenceService(
                prices, bulletins, predictions, syncLogs, products, owners, festivals, notifications,
                marketPriceService, aiClient,
                baseUrl + "/secondary",
                baseUrl + "/packaged",
                baseUrl,
                baseUrl,
                "SmartStock-Test/1.0");
    }

    @AfterEach
    void tearDown() {
        if (mockExternalServer != null) {
            mockExternalServer.stop(0);
        }
    }

    @Test
    void syncAllSourcesCollectsAgmarknetWholesaleAndPackagedFeedsAndDiscoversNearbyMarkets() {
        Product atta = new Product(shop, "Whole Wheat Atta 5kg", "SKU-1", "Staples", "bag",
                new BigDecimal("210.00"), new BigDecimal("240.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(atta, "id", 1L);
        Product tomato = new Product(shop, "Fresh Tomato", "SKU-2", "Vegetables", "kg",
                new BigDecimal("20.00"), new BigDecimal("28.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(tomato, "id", 2L);
        when(products.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of(atta, tomato));

        MarketIntelligenceDtos.MarketSyncSummaryResponse summary = intelligenceService.syncAllSources(PRINCIPAL, "MANUAL");

        assertTrue(summary.agmarknetImported() >= 1);
        assertEquals(1, summary.secondaryImported());
        assertEquals(1, summary.packagedImported());
        assertEquals(2, summary.productsMatched());
        assertTrue(summary.marketsDiscovered() >= 2);
        assertEquals("Wheat", atta.getMarketCommodity());
        assertEquals("Tomato", tomato.getMarketCommodity());

        verify(syncLogs, atLeastOnce()).save(any());
    }

    @Test
    void scheduledMarketSyncRunsAcrossShopsSafely() {
        when(products.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of());
        MarketIntelligenceScheduler scheduler = new MarketIntelligenceScheduler(owners, intelligenceService, true);
        scheduler.runScheduledMarketSync();
        verify(syncLogs, atLeastOnce()).save(any());
    }

    @Test
    void providerStatusShowsConfigurationAndKeepsOpenFoodFactsMetadataOnly() {
        when(syncLogs.findTop20ByShop_IdOrderBySyncedAtDesc(100L)).thenReturn(List.of());
        when(prices.findAllByShop_IdOrderByPriceDateDesc(100L)).thenReturn(List.of());

        var statuses = intelligenceService.providerStatuses(PRINCIPAL);

        assertEquals("CONFIGURED_NOT_TESTED", statuses.getFirst().status());
        assertTrue(statuses.stream().anyMatch(status -> status.provider().equals(CedaMarketPriceService.SOURCE_NAME)
                && status.status().equals("MISSING_CREDENTIALS")));
        assertEquals("METADATA_ONLY_NOT_A_PRICE_FEED", statuses.getLast().status());
        assertTrue(statuses.getLast().lastDiagnostic().contains("no price observations"));
    }

    @Test
    void validatesPendingPredictionsAgainstActualSubsequentMarketPrices() {
        LocalDate baseDate = LocalDate.now().minusDays(4);
        MarketPricePrediction pending = new MarketPricePrediction(
                shop, "Tomato", "Bengaluru", "KR Market", "kg",
                "INCREASE", new BigDecimal("15.00"),
                new BigDecimal("30.0000"), new BigDecimal("34.5000"),
                3, LocalDate.now().minusDays(1), LocalDate.now().plusDays(10),
                "medium", 2, "data.gov.in AGMARKNET", "Rising trend");
        ReflectionTestUtils.setField(pending, "createdAt", Instant.now().minusSeconds(4 * 86400L));

        when(predictions.findAllByShop_IdAndValidationStatus(100L, "PENDING")).thenReturn(List.of(pending));
        when(predictions.findTop50ByShop_IdOrderByCreatedAtDesc(100L)).thenReturn(List.of(pending));
        MarketPrice observedActual = new MarketPrice(
                shop, "Tomato", "Bengaluru", "KR Market", new BigDecimal("36.0000"),
                "kg", LocalDate.now(), "data.gov.in AGMARKNET", Instant.now());
        when(prices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                100L, "Tomato", "Bengaluru")).thenReturn(List.of(observedActual));
        when(prices.findAllByShop_IdOrderByPriceDateDesc(100L)).thenReturn(List.of(observedActual));
        when(aiClient.post(eq("/api/v1/ai/market-intelligence"), any(), any()))
                .thenThrow(new AiIntegrationException("AI service down"));

        // Overview must STILL succeed gracefully even while AI service is unavailable, AND validate the outcome!
        MarketIntelligenceDtos.MarketIntelligenceOverviewResponse overview = intelligenceService.overview(PRINCIPAL);

        assertFalse(overview.aiAnalysisAvailable());
        assertEquals("VALIDATED_HIT", pending.getValidationStatus());
        assertEquals(Boolean.TRUE, pending.getDirectionAccurate());
        assertEquals(new BigDecimal("36.0000"), pending.getActualPrice());
        assertEquals(1, overview.validationScorecard().validatedCount());
        assertEquals(1, overview.validationScorecard().hitsCount());
        assertEquals(new BigDecimal("100.00"), overview.validationScorecard().directionalAccuracyPercent());
    }

    @Test
    void manualOverrideCommodityIsPreservedDuringAutoMatch() {
        Product custom = new Product(shop, "Organic Red Tomato", "SKU-9", "Vegetables", "kg",
                new BigDecimal("30.00"), new BigDecimal("40.00"), new BigDecimal("5.00"));
        custom.mapMarketCommodity("Local Heirloom Tomato");
        when(products.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of(custom));
        when(prices.findAllByShop_IdOrderByPriceDateDesc(100L)).thenReturn(List.of());

        List<MarketIntelligenceDtos.ProductCommodityMatchResponse> matches =
                intelligenceService.autoMatchProducts(PRINCIPAL, true);

        assertEquals(1, matches.size());
        assertFalse(matches.getFirst().autoApplied());
        assertEquals("Local Heirloom Tomato", custom.getMarketCommodity());
    }

    @Test
    void productWisePricesPrioritizesDistrictAliasesConvertsQuintalToKgAndLabelsAlternatives() {
        shop.setCity("Bengaluru");
        shop.setState("Karnataka");
        Product tomato = new Product(shop, "Fresh Tomato", "TOM-1", "Vegetables", "kg",
                new BigDecimal("25.00"), new BigDecimal("40.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(tomato, "id", 1L);
        Product onion = new Product(shop, "Red Onion", "ONI-1", "Vegetables", "kg",
                new BigDecimal("30.00"), new BigDecimal("45.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(onion, "id", 2L);
        Product soybean = new Product(shop, "Yellow Soybean", "SOY-1", "Grains", "kg",
                new BigDecimal("50.00"), new BigDecimal("70.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(soybean, "id", 3L);
        Product soap = new Product(shop, "Bath Soap", "SOP-1", "Household", "pcs",
                new BigDecimal("20.00"), new BigDecimal("30.00"), new BigDecimal("5.00"));
        ReflectionTestUtils.setField(soap, "id", 4L);

        MarketPrice otherTomato = new MarketPrice(shop, "Tomato", "Baran", "Baran APMC",
                new BigDecimal("1800.00"), "quintal", LocalDate.now(), "data.gov.in AGMARKNET", Instant.now());
        otherTomato.enrichDetails(new BigDecimal("1500.00"), new BigDecimal("2000.00"), null, null, "COMMODITY", null, null);
        MarketPrice localTomato = new MarketPrice(shop, "Tomato", "Bangalore Urban", "Yeshwanthpur APMC",
                new BigDecimal("2400.00"), "quintal", LocalDate.now().minusDays(1), "data.gov.in AGMARKNET", Instant.now());
        localTomato.enrichDetails(new BigDecimal("2000.00"), new BigDecimal("2800.00"), null, null, "COMMODITY", null, null);
        localTomato.recordSourceDetails("src-1", "AGMARKNET_MODAL_MANDI_PRICE", "Karnataka", "INR");
        MarketPrice staleOnion = new MarketPrice(shop, "Onion", "Pune", "Pune APMC",
                new BigDecimal("3200.00"), "quintal", LocalDate.now().minusDays(12), "data.gov.in AGMARKNET",
                Instant.now().minusSeconds(12 * 86400));
        staleOnion.recordSourceDetails("src-2", "AGMARKNET_MODAL_MANDI_PRICE", "Maharashtra", "INR");

        when(products.findAllByShop_IdOrderByNameAsc(100L)).thenReturn(List.of(tomato, onion, soybean, soap));
        when(prices.findAllByShop_IdOrderByPriceDateDesc(100L)).thenReturn(List.of(otherTomato, localTomato, staleOnion));

        List<MarketIntelligenceDtos.ProductMarketPriceResponse> result =
                intelligenceService.productWisePrices(PRINCIPAL, null);

        assertEquals(4, result.size());
        var tomatoRow = result.get(0);
        assertEquals("LOCAL_PRICE", tomatoRow.status());
        assertEquals("Yeshwanthpur APMC", tomatoRow.marketName());
        assertEquals(new BigDecimal("24.0000"), tomatoRow.normalizedModalPrice());
        assertEquals(new BigDecimal("20.0000"), tomatoRow.normalizedMinPrice());
        assertEquals(new BigDecimal("28.0000"), tomatoRow.normalizedMaxPrice());
        assertEquals("kg", tomatoRow.normalizedUnit());
        assertFalse(tomatoRow.stale());

        var onionRow = result.get(1);
        assertEquals("OTHER_AREA_ALTERNATIVE", onionRow.status());
        assertTrue(onionRow.stale());
        assertEquals(new BigDecimal("32.0000"), onionRow.normalizedModalPrice());

        var soyRow = result.get(2);
        assertEquals("NO_OBSERVATION", soyRow.status());
        assertEquals("Soyabean", soyRow.mappedCommodity());

        var soapRow = result.get(3);
        assertEquals("UNMAPPED", soapRow.status());
    }

    private static void respondJson(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws java.io.IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}
