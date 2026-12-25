package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.festival.FestivalEventService;
import com.smartstock.entities.Product;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.Shop;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.products.ProductCatalogService;
import com.smartstock.products.ProductResponse;
import com.smartstock.purchases.SupplierQuoteService;
import com.smartstock.purchases.SupplierQuoteResponse;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.StockMovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AiIntegrationServiceTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    private static final Shop SHOP = new Shop("Corner Shop", "Main Street");

    @Mock
    private AiClient aiClient;

    @Mock
    private ProductCatalogService productCatalogService;

    @Mock
    private SaleItemRepository saleItemRepository;

    @Mock
    private MarketPriceRepository marketPriceRepository;

    @Mock
    private SupplierQuoteService supplierQuoteService;

    @Mock
    private StockMovementRepository stockMovementRepository;

    @Captor
    private ArgumentCaptor<Object> payloadCaptor;

    private AiIntegrationService service;

    @BeforeEach
    void setUp() {
        service = new AiIntegrationService(aiClient, productCatalogService, saleItemRepository);
    }

    @Test
    void statusDelegatesToAiClient() {
        AiDtos.StatusResponse expected = new AiDtos.StatusResponse("ok", List.of("inventory-insights"));
        when(aiClient.get("/api/v1/ai/status", AiDtos.StatusResponse.class)).thenReturn(expected);

        AiDtos.StatusResponse result = service.status();
        assertEquals("ok", result.status());
        verify(aiClient).get("/api/v1/ai/status", AiDtos.StatusResponse.class);
    }

    @Test
    void inventoryInsightsQueriesOnlyAuthenticatedShopProducts() {
        ProductResponse product = new ProductResponse(
                7L, "Rice", "RICE-1", "Pantry", null, "kg", new BigDecimal("2.50"),
                new BigDecimal("3.00"), new BigDecimal("5.00"), true, new BigDecimal("12.00"), false);
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(List.of(product));
        when(aiClient.post(eq("/api/v1/ai/inventory-insights"), any(), eq(AiDtos.InventoryInsightsResponse.class)))
                .thenReturn(new AiDtos.InventoryInsightsResponse("2026-11-25T12:00:00Z", 1, 0, 0, List.of()));

        AiDtos.InventoryInsightsResponse response = service.inventoryInsights(OWNER);
        assertNotNull(response);

        verify(productCatalogService).listProducts(OWNER, null);
        verify(aiClient).post(eq("/api/v1/ai/inventory-insights"), payloadCaptor.capture(), eq(AiDtos.InventoryInsightsResponse.class));

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> products = (List<Map<String, Object>>) payload.get("products");
        assertEquals(1, products.size());
        assertEquals(7L, products.get(0).get("product_id"));
        assertEquals("Rice", products.get(0).get("product_name"));
    }

    @Test
    void demandForecastQueriesAuthenticatedShopAndAggregatesSales() {
        ProductResponse product = new ProductResponse(
                7L, "Rice", "RICE-1", "Pantry", null, "kg", new BigDecimal("2.50"),
                new BigDecimal("3.00"), new BigDecimal("5.00"), true, new BigDecimal("12.00"), false);
        when(productCatalogService.getProduct(OWNER, 7L)).thenReturn(product);

        Product p = new Product(SHOP, "Rice", "RICE-1", "Pantry", "kg", new BigDecimal("2.50"), new BigDecimal("3.00"), new BigDecimal("5.00"));
        Sale s1 = new Sale(SHOP, Instant.parse("2026-01-01T10:00:00Z"), new BigDecimal("5.00"));
        SaleItem item1 = new SaleItem(SHOP, s1, p, 1, new BigDecimal("2.00"), "kg", new BigDecimal("2.50"), new BigDecimal("5.00"));

        Sale s2 = new Sale(SHOP, Instant.parse("2026-01-01T15:00:00Z"), new BigDecimal("7.50"));
        SaleItem item2 = new SaleItem(SHOP, s2, p, 1, new BigDecimal("3.00"), "kg", new BigDecimal("2.50"), new BigDecimal("7.50"));

        when(saleItemRepository.findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(100L, 7L))
                .thenReturn(List.of(item1, item2));

        when(aiClient.post(eq("/api/v1/ai/demand-forecast"), any(), eq(AiDtos.DemandForecastResponse.class)))
                .thenReturn(new AiDtos.DemandForecastResponse(
                        7L, 30, List.of(new BigDecimal("5.00")), new BigDecimal("150.00"),
                        "low", "medium", "sufficient", "linear_regression", Map.of(),
                        "unvalidated_predictive_accuracy", "Verified history"));

        AiDtos.DemandForecastResponse response = service.demandForecast(
                OWNER, new AiDtos.DemandForecastRequest(7L, 30));
        assertNotNull(response);

        verify(productCatalogService).getProduct(OWNER, 7L);
        verify(saleItemRepository).findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(100L, 7L);
        verify(aiClient).post(eq("/api/v1/ai/demand-forecast"), payloadCaptor.capture(), eq(AiDtos.DemandForecastResponse.class));

        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> observations = (List<Map<String, Object>>) payload.get("observations");
        assertEquals(1, observations.size(), "Observations for the same date must be merged");
        assertEquals("2026-01-01", observations.get(0).get("date"));
        assertEquals("5.0000", observations.get(0).get("quantity"));
    }

    @Test
    void demandForecastRejectsInvalidHorizonOrMissingProduct() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.demandForecast(OWNER, new AiDtos.DemandForecastRequest(null, 30)));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.demandForecast(OWNER, new AiDtos.DemandForecastRequest(7L, 0)));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.demandForecast(OWNER, new AiDtos.DemandForecastRequest(7L, 400)));
    }

    @Test
    void procurementRecommendationsScopesToShopAndAcceptsBudget() {
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(Collections.emptyList());
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(100L)).thenReturn(Collections.emptyList());
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(), eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-11-25T12:00:00Z", Collections.emptyList()));

        AiDtos.ProcurementRecommendationsResponse response = service.procurementRecommendations(
                OWNER, new AiDtos.ProcurementRecommendationsRequest(7, 30, new BigDecimal("500.00")));
        assertNotNull(response);

        verify(productCatalogService).listProducts(OWNER, null);
        verify(saleItemRepository).findAllByShop_IdOrderBySale_SoldAtAsc(100L);
        verify(aiClient).post(eq("/api/v1/ai/procurement-recommendations"), payloadCaptor.capture(),
                eq(AiDtos.ProcurementRecommendationsResponse.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        assertEquals("500.00", payload.get("available_budget"));
    }

    @Test
    void procurementRecommendationsUsesOnlyCallingOwnersShopForDifferentTenant() {
        ShopOwnerPrincipal otherShopOwner = new ShopOwnerPrincipal(20L, 200L);
        when(productCatalogService.listProducts(otherShopOwner, null)).thenReturn(Collections.emptyList());
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(200L)).thenReturn(Collections.emptyList());
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(),
                eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-11-25T12:00:00Z", List.of()));

        service.procurementRecommendations(otherShopOwner,
                new AiDtos.ProcurementRecommendationsRequest(7, 30, null));

        verify(productCatalogService).listProducts(otherShopOwner, null);
        verify(saleItemRepository).findAllByShop_IdOrderBySale_SoldAtAsc(200L);
    }

    @Test
    void procurementRecommendationsPassesOnlyHistoricalFestivalContextToAi() {
        ProductResponse product = new ProductResponse(7L, "Rice", "RICE-1", "Pantry", null, "kg",
                new BigDecimal("2.50"), new BigDecimal("3.00"), new BigDecimal("5.00"),
                true, new BigDecimal("12.00"), false);
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(List.of(product));
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(100L)).thenReturn(Collections.emptyList());
        FestivalEventService festivalEvents = org.mockito.Mockito.mock(FestivalEventService.class);
        when(festivalEvents.procurementContext(OWNER, 30)).thenReturn(Map.of(7L,
                new FestivalEventService.FestivalProcurementContext("Ugadi", new BigDecimal("1.5000"), 4, 2, "low")));
        AiIntegrationService integrated = new AiIntegrationService(
                aiClient, productCatalogService, saleItemRepository, festivalEvents);
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(),
                eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-11-25T12:00:00Z", List.of()));

        integrated.procurementRecommendations(OWNER,
                new AiDtos.ProcurementRecommendationsRequest(7, 30, null));

        verify(aiClient).post(eq("/api/v1/ai/procurement-recommendations"), payloadCaptor.capture(),
                eq(AiDtos.ProcurementRecommendationsResponse.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        assertFalse(payload.containsKey("festivals"),
                "CAPI receives historical factors only on product contexts; legacy blanket event multipliers are excluded.");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) payload.get("products");
        assertEquals("Ugadi", contexts.get(0).get("festival_calendar_event"));
        assertEquals("1.5000", contexts.get(0).get("festival_demand_factor"));
        assertEquals(4, contexts.get(0).get("festival_days_until"));
        assertEquals(2, contexts.get(0).get("festival_duration_days"));
        assertEquals("low", contexts.get(0).get("festival_confidence"));
    }

    @Test
    void procurementLooksUpMappedMarketCommodityInsteadOfCatalogName() {
        ProductResponse product = new ProductResponse(7L, "Local Tomatoes", "T-1", "Produce", "Tomato",
                "kg", new BigDecimal("20"), new BigDecimal("30"), new BigDecimal("2"),
                true, new BigDecimal("8"), false);
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(List.of(product));
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(100L)).thenReturn(Collections.emptyList());
        AiIntegrationService integrated = new AiIntegrationService(aiClient, productCatalogService, saleItemRepository,
                null, null, marketPriceRepository, null, null, null);
        when(marketPriceRepository.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                100L, "Tomato", "Sarjapur")).thenReturn(Collections.emptyList());
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(),
                eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-11-25T12:00:00Z", List.of()));

        integrated.procurementRecommendations(OWNER, new AiDtos.ProcurementRecommendationsRequest(5, 30, null, "Sarjapur"));

        verify(marketPriceRepository).findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                100L, "Tomato", "Sarjapur");
    }

    @Test
    void procurementFallsBackToLatestShopObservationWhenLocalityHasNoPrice() {
        ProductResponse product = new ProductResponse(7L, "Tomatoes", "T-1", "Produce", "Tomato", "kg",
                new BigDecimal("20"), new BigDecimal("30"), new BigDecimal("2"), true, new BigDecimal("8"), false);
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(List.of(product));
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(100L)).thenReturn(Collections.emptyList());
        MarketPrice otherLocality = new MarketPrice(SHOP, "Tomato", "Bengaluru", "KR Market", new BigDecimal("35"),
                "kg", LocalDate.now(), "AGMARKNET", Instant.now());
        when(marketPriceRepository.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                100L, "Tomato", "Sarjapur")).thenReturn(Collections.emptyList());
        when(marketPriceRepository.findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(100L, "Tomato"))
                .thenReturn(List.of(otherLocality));
        AiIntegrationService integrated = new AiIntegrationService(aiClient, productCatalogService, saleItemRepository,
                null, null, marketPriceRepository, null, null, null);
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(),
                eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-11-25T12:00:00Z", List.of()));

        integrated.procurementRecommendations(OWNER, new AiDtos.ProcurementRecommendationsRequest(5, 30, null, "Sarjapur"));

        verify(aiClient).post(eq("/api/v1/ai/procurement-recommendations"), payloadCaptor.capture(),
                eq(AiDtos.ProcurementRecommendationsResponse.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) payload.get("products");
        assertEquals(true, contexts.getFirst().get("market_area_fallback"));
        assertEquals("Bengaluru", contexts.getFirst().get("market_area"));
        assertNotNull(contexts.getFirst().get("market_area_fallback_reason"));
    }

    @Test
    void procurementSendsCurrentSupplierQuotesWithLeadAndReliabilityContext() {
        ProductResponse product = new ProductResponse(7L, "Rice", "R-1", "Grocery", null, "kg",
                new BigDecimal("10"), new BigDecimal("15"), new BigDecimal("2"), true, new BigDecimal("3"), false);
        when(productCatalogService.listProducts(OWNER, null)).thenReturn(List.of(product));
        when(saleItemRepository.findAllByShop_IdOrderBySale_SoldAtAsc(100L)).thenReturn(Collections.emptyList());
        when(supplierQuoteService.list(OWNER, 7L)).thenReturn(List.of(new SupplierQuoteResponse(3L, 9L,
                "Grain House", 7L, true, "Rice", "kg", new BigDecimal("8.50"), new BigDecimal("40"),
                4, LocalDate.now(), LocalDate.now().plusDays(7), false, new BigDecimal("90"), 10,
                "Complete purchase receipt rate.")));
        AiIntegrationService integrated = new AiIntegrationService(aiClient, productCatalogService, saleItemRepository,
                null, null, null, null, null, null, supplierQuoteService);
        when(aiClient.post(eq("/api/v1/ai/procurement-recommendations"), any(),
                eq(AiDtos.ProcurementRecommendationsResponse.class)))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-12-12T00:00:00Z", List.of()));

        integrated.procurementRecommendations(OWNER, new AiDtos.ProcurementRecommendationsRequest(null, 30, null));

        verify(aiClient).post(eq("/api/v1/ai/procurement-recommendations"), payloadCaptor.capture(),
                eq(AiDtos.ProcurementRecommendationsResponse.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> contexts = (List<Map<String, Object>>) payload.get("products");
        assertEquals(4, contexts.getFirst().get("lead_time_days"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> quoteContexts = (List<Map<String, Object>>) contexts.getFirst().get("supplier_quotes");
        assertEquals("Grain House", quoteContexts.getFirst().get("supplier_name"));
        assertEquals("90.0000", quoteContexts.getFirst().get("reliability_score"));
    }

    @Test
    void demandForecastMarksDaysWhenTheShopLedgerShowsStockout() {
        Product product = new Product(SHOP, "Rice", "R-1", "Pantry", "kg",
                BigDecimal.TEN, new BigDecimal("15"), BigDecimal.ONE);
        ReflectionTestUtils.setField(product, "id", 7L);
        ProductResponse productResponse = new ProductResponse(7L, "Rice", "R-1", "Pantry", "Rice", "kg",
                BigDecimal.ZERO, new BigDecimal("10"), BigDecimal.ONE, true, BigDecimal.TEN, false);
        when(productCatalogService.getProduct(OWNER, 7L)).thenReturn(productResponse);

        Instant soldAt = Instant.now().minusSeconds(30);
        Sale sale = new Sale(SHOP, soldAt, BigDecimal.ONE);
        SaleItem saleItem = new SaleItem(SHOP, sale, product, 1, BigDecimal.TEN, "kg", BigDecimal.ONE, BigDecimal.TEN);
        when(saleItemRepository.findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(100L, 7L))
                .thenReturn(List.of(saleItem));
        StockMovement opening = new StockMovement(SHOP, product, StockMovementType.OPENING,
                BigDecimal.TEN, "kg", null, null, "Opening stock");
        StockMovement saleMovement = new StockMovement(SHOP, product, StockMovementType.SALE,
                BigDecimal.TEN.negate(), "kg", null, saleItem);
        ReflectionTestUtils.setField(opening, "createdAt", soldAt.minusSeconds(60));
        ReflectionTestUtils.setField(saleMovement, "createdAt", soldAt);
        when(stockMovementRepository.findAllByShop_IdOrderByCreatedAtAscIdAsc(100L))
                .thenReturn(List.of(opening, saleMovement));
        AiIntegrationService integrated = new AiIntegrationService(aiClient, productCatalogService, saleItemRepository,
                null, null, null, null, null, null, null, stockMovementRepository);
        when(aiClient.post(eq("/api/v1/ai/demand-forecast"), any(), eq(AiDtos.DemandForecastResponse.class)))
                .thenReturn(new AiDtos.DemandForecastResponse(7L, 7, List.of(), BigDecimal.ZERO,
                        "test", "low", "limited", "trailing_7_day_mean", Map.of(),
                        "unvalidated_predictive_accuracy", "test"));

        integrated.demandForecast(OWNER, new AiDtos.DemandForecastRequest(7L, 7));

        verify(aiClient).post(eq("/api/v1/ai/demand-forecast"), payloadCaptor.capture(),
                eq(AiDtos.DemandForecastResponse.class));
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) payloadCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> observations = (List<Map<String, Object>>) payload.get("observations");
        assertEquals(true, observations.getFirst().get("stockout_constrained"));
    }
}
