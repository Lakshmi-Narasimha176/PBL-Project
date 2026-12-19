package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.MarketPrice;
import com.smartstock.entities.PaymentStatus;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.entities.Supplier;
import com.smartstock.entities.SupplierProductQuote;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.repositories.SupplierProductQuoteRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_AI_LIVE_INTEGRATION", matches = "true")
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class AiLiveIntegrationTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
        registry.add("smartstock.ai.base-url", () -> "http://127.0.0.1:8000");
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired ProductRepository products;
    @Autowired StockMovementRepository movements;
    @Autowired PurchaseRepository purchases;
    @Autowired PurchaseItemRepository purchaseItems;
    @Autowired SupplierRepository suppliers;
    @Autowired SupplierProductQuoteRepository supplierQuotes;
    @Autowired FestivalEventRepository festivalEvents;
    @Autowired MarketPriceRepository marketPrices;
    @Autowired SaleRepository sales;
    @Autowired SaleItemRepository saleItems;
    @Autowired JdbcTemplate jdbc;

    private Shop shop;
    private ShopOwner owner;
    private Product product;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("AI live integration " + suffix, "Test"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "ai-live-" + suffix + "@example.test", "not-used"));
        product = products.save(new Product(shop, "AI live product " + suffix, "AI-" + suffix, "Food", "each",
                new BigDecimal("3.0000"), new BigDecimal("10.0000"), new BigDecimal("5.0000")));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING,
                new BigDecimal("1.0000"), product.getUnit(), null, null, "AI integration opening"));
    }

    @Test
    void authenticatedJavaEndpointsCallLiveFastApiWithPersistedShopData() throws Exception {
        String ownerToken = token();
        mockMvc.perform(get("/api/v1/ai/status")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.supported_capabilities[0]").value("inventory-insights"));

        mockMvc.perform(get("/api/v1/ai/inventory-insights")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product_count").value(1))
                .andExpect(jsonPath("$.low_stock_count").value(1))
                .andExpect(jsonPath("$.risks[0].product_id").value(product.getId()))
                .andExpect(jsonPath("$.risks[0].risk_type").value("approaching_threshold"));

        mockMvc.perform(post("/api/v1/ai/demand-forecast")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":%d,"horizonDays":7}
                                """.formatted(product.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.forecast_horizon_days").value(7))
                .andExpect(jsonPath("$.data_sufficiency").value("insufficient"))
                .andExpect(jsonPath("$.model_or_rule").value("trailing_7_day_mean"))
                .andExpect(jsonPath("$.predicted_total_quantity").value(0));

        mockMvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"leadTimeDays":10,"horizonDays":7,"availableBudget":8}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[0].product_id").value(product.getId()))
                .andExpect(jsonPath("$.recommendations[0].data_sufficiency").value("insufficient"))
                .andExpect(jsonPath("$.recommendations[0].recommendation_type").value("budget_constrained"))
                .andExpect(jsonPath("$.recommendations[0].suggested_quantity").value(2.6667));
    }

    @Test
    void liveProcurementRequestUsesPersistedFestivalAndLocalMarketContext() throws Exception {
        shop.updateMarketProfile("Sarjapur", "Asia/Kolkata");
        shops.save(shop);
        LocalDate today = LocalDate.now(ZoneId.of(shop.getTimezone()));
        Product unlinkedProduct = products.save(new Product(shop, "Unlinked festival product " + product.getSku(),
                "UNLINKED-" + product.getSku(), "Food", "each", new BigDecimal("3.0000"),
                new BigDecimal("10.0000"), new BigDecimal("5.0000")));
        movements.save(new StockMovement(shop, unlinkedProduct, StockMovementType.OPENING,
                new BigDecimal("10.0000"), unlinkedProduct.getUnit(), null, null, "AI integration opening"));
        marketPrices.save(new MarketPrice(shop, product.getName(), "Sarjapur", "Sarjapur APMC",
                new BigDecimal("2.5000"), product.getUnit(), today, "Integration market fixture", Instant.now()));
        for (int yearsAgo : List.of(2, 1)) {
            LocalDate previousEventDate = today.minusYears(yearsAgo);
            festivalEvents.save(new FestivalEvent(shop, "Ugadi", "Karnataka", "Bengaluru",
                    previousEventDate, previousEventDate, Set.of(product.getId(), unlinkedProduct.getId())));
            for (int daysBefore = 28; daysBefore >= 1; daysBefore--) {
                recordFestivalHistoryDay(previousEventDate.minusDays(daysBefore), unlinkedProduct, 1, 1);
            }
            recordFestivalHistoryDay(previousEventDate, unlinkedProduct, 4, 1);
        }
        for (int daysAgo = 14; daysAgo >= 1; daysAgo--) {
            Sale sale = sales.save(new Sale(shop, Instant.now().minusSeconds(daysAgo * 86_400L),
                    BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.TEN, "CASH"));
            saleItems.save(new SaleItem(shop, sale, product, 1, BigDecimal.ONE, product.getUnit(),
                    BigDecimal.TEN, BigDecimal.TEN, new BigDecimal("3.0000")));
            saleItems.save(new SaleItem(shop, sale, unlinkedProduct, 2, BigDecimal.ONE, unlinkedProduct.getUnit(),
                    BigDecimal.TEN, BigDecimal.TEN, new BigDecimal("3.0000")));
        }

        JsonNode baseline = requestLiveProcurement();
        festivalEvents.save(new FestivalEvent(shop, "Ugadi", "Karnataka", "Bengaluru",
                today.plusDays(1), today.plusDays(1), Set.of(product.getId())));

        JsonNode withFestival = requestLiveProcurement();
        assertEquals(product.getId().longValue(), recommendation(withFestival, product.getId()).path("product_id").asLong());
        assertEquals(unlinkedProduct.getId().longValue(),
                recommendation(withFestival, unlinkedProduct.getId()).path("product_id").asLong());
        assertEquals("Sarjapur APMC, Sarjapur",
                recommendation(withFestival, product.getId()).path("suggested_market").asText());
        assertTrue(recommendation(withFestival, product.getId()).path("reason").asText()
                .contains("Historical Ugadi sales"));
        assertTrue(recommendation(withFestival, product.getId()).path("forecast_demand").asDouble()
                > recommendation(baseline, product.getId()).path("forecast_demand").asDouble());
        assertEquals(recommendation(baseline, unlinkedProduct.getId()).path("forecast_demand").asDouble(),
                recommendation(withFestival, unlinkedProduct.getId()).path("forecast_demand").asDouble(), 0.0001);
        assertTrue(recommendation(withFestival, product.getId()).path("expected_cost").isNumber());
    }

    @Test
    void liveRecommendationsRespondToStockOpenOrdersQuotesPricesAndMarketFallback() throws Exception {
        shop.updateMarketProfile("Sarjapur", "Asia/Kolkata");
        shops.save(shop);
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        marketPrices.save(new MarketPrice(shop, product.getName(), "Sarjapur", "Sarjapur APMC",
                new BigDecimal("1.5000"), product.getUnit(), today.minusDays(1), "Live integration low price", Instant.now()));

        JsonNode baseline = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(4.0, baseline.path("suggested_quantity").asDouble(), 0.0001);
        movements.save(new StockMovement(shop, product, StockMovementType.ADJUSTMENT,
                new BigDecimal("2.0000"), product.getUnit(), null, null, "AI live stock response scenario"));
        JsonNode increasedStock = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(2.0, increasedStock.path("suggested_quantity").asDouble(), 0.0001);

        marketPrices.save(new MarketPrice(shop, product.getName(), "Sarjapur", "Sarjapur APMC",
                new BigDecimal("4.0000"), product.getUnit(), today, "Live integration changed price", Instant.now()));
        JsonNode changedMarket = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(increasedStock.path("suggested_quantity").asDouble(),
                changedMarket.path("suggested_quantity").asDouble(), 0.0001);
        assertNotEquals(increasedStock.path("expected_cost").asDouble(),
                changedMarket.path("expected_cost").asDouble());

        Supplier supplier = suppliers.save(new Supplier(shop, "AI live quote " + product.getSku()));
        supplierQuotes.save(new SupplierProductQuote(shop, supplier, product, new BigDecimal("2.2000"),
                new BigDecimal("10.0000"), 1, today, today.plusDays(5)));
        JsonNode withQuote = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(supplier.getName(), withQuote.path("suggested_supplier").asText());
        assertEquals(2.2, withQuote.path("supplier_quote_price").asDouble(), 0.0001);
        assertEquals(1, withQuote.path("supplier_lead_time_days").asInt());

        Purchase order = purchases.save(new Purchase(shop, supplier, Instant.now(), new BigDecimal("11.0000")));
        order.markOrdered();
        purchases.save(order);
        purchaseItems.save(new PurchaseItem(shop, order, product, 1, new BigDecimal("5.0000"), product.getUnit(),
                new BigDecimal("2.2000"), new BigDecimal("11.0000")));
        JsonNode withOpenOrder = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(0.0, withOpenOrder.path("suggested_quantity").asDouble(), 0.0001);
        assertEquals("insufficient_data", withOpenOrder.path("recommendation_type").asText());

        Product fallbackProduct = products.save(new Product(shop, "Fallback market product " + product.getSku(),
                "FALLBACK-" + product.getSku(), "Food", "each", new BigDecimal("3.0000"),
                new BigDecimal("10.0000"), new BigDecimal("5.0000")));
        movements.save(new StockMovement(shop, fallbackProduct, StockMovementType.OPENING,
                new BigDecimal("1.0000"), fallbackProduct.getUnit(), null, null, "AI fallback scenario opening"));
        marketPrices.save(new MarketPrice(shop, fallbackProduct.getName(), "Bengaluru", "Bengaluru Wholesale",
                new BigDecimal("2.5000"), fallbackProduct.getUnit(), today, "Fallback locality integration", Instant.now()));
        JsonNode fallback = recommendation(requestLiveProcurement(), fallbackProduct.getId());
        assertTrue(fallback.path("market_area_fallback").asBoolean());
        assertTrue(fallback.path("market_area_fallback_reason").asText().contains("No observation was available for Sarjapur"));
        assertTrue(fallback.path("reason").asText().contains("best available shop-recorded locality match"));
    }

    @Test
    void persistedRecommendationReviewIsReadOnlyAndOwnerApprovalReceivesPurchaseIntoStock() throws Exception {
        Supplier supplier = suppliers.save(new Supplier(shop, "E2E supplier " + product.getSku()));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        supplierQuotes.save(new SupplierProductQuote(shop, supplier, product,
                new BigDecimal("2.0000"), new BigDecimal("100.0000"), 1, today, today.plusDays(5)));
        String ownerToken = token();
        long initialPurchases = jdbc.queryForObject("SELECT COUNT(*) FROM purchases WHERE shop_id = ?", Long.class, shop.getId());
        long initialMovements = jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND product_id = ?",
                Long.class, shop.getId(), product.getId());
        long initialBatches = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_batches WHERE shop_id = ? AND product_id = ?",
                Long.class, shop.getId(), product.getId());
        BigDecimal initialStock = stockQuantity();

        JsonNode recommendation = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(0, initialStock.compareTo(recommendation.path("current_stock").decimalValue()));
        assertTrue(recommendation.path("suggested_quantity").decimalValue().signum() > 0,
                "Persisted low stock must result in a positive recommendation.");
        assertTrue(recommendation.path("suggested_supplier_id").asLong() == supplier.getId(),
                "The persisted current supplier quote must influence supplier selection.");

        JsonNode reviewedAgain = recommendation(requestLiveProcurement(), product.getId());
        assertEquals(recommendation.path("suggested_quantity").decimalValue(),
                reviewedAgain.path("suggested_quantity").decimalValue());
        assertEquals(initialPurchases, jdbc.queryForObject("SELECT COUNT(*) FROM purchases WHERE shop_id = ?", Long.class, shop.getId()));
        assertEquals(initialMovements, jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND product_id = ?", Long.class, shop.getId(), product.getId()));
        assertEquals(initialBatches, jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_batches WHERE shop_id = ? AND product_id = ?", Long.class, shop.getId(), product.getId()));
        assertEquals(0, initialStock.compareTo(stockQuantity()));

        BigDecimal approvedQuantity = recommendation.path("suggested_quantity").decimalValue().setScale(4,
                java.math.RoundingMode.HALF_UP);
        String purchaseBody = objectMapper.createObjectNode()
                .put("supplierId", supplier.getId())
                .put("purchasedAt", Instant.now().toString())
                .put("paymentStatus", "UNPAID")
                .put("additionalCharges", 0)
                .set("items", objectMapper.createArrayNode().add(objectMapper.createObjectNode()
                        .put("productId", product.getId())
                        .put("quantity", approvedQuantity.toPlainString())
                        .put("unitCost", "2.0000")
                        .put("discountAmount", "0.0000")
                        .put("taxRate", "0.0000")
                        .put("suggestedBatchNumber", "E2E-" + product.getSku())
                        .put("suggestedExpiryDate", today.plusDays(90).toString())))
                .toString();
        String createdBody = mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(purchaseBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.items[0].quantity").value(approvedQuantity.doubleValue()))
                .andReturn().getResponse().getContentAsString();
        long purchaseId = objectMapper.readTree(createdBody).path("id").asLong();
        long purchaseItemId = objectMapper.readTree(createdBody).path("items").get(0).path("id").asLong();
        assertEquals(initialPurchases + 1, jdbc.queryForObject("SELECT COUNT(*) FROM purchases WHERE shop_id = ?", Long.class, shop.getId()));
        assertEquals(0, initialStock.compareTo(stockQuantity()));

        mockMvc.perform(post("/api/v1/purchases/{id}/order", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ORDERED"));
        mockMvc.perform(post("/api/v1/purchases/{id}/receive", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"purchaseItemId":%d,"receivedQuantity":"%s",
                                  "batchNumber":"E2E-%s","expiryDate":"%s"}]}
                                """.formatted(purchaseItemId, approvedQuantity.toPlainString(), product.getSku(),
                                        today.plusDays(90))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RECEIVED"));

        assertEquals(0, approvedQuantity.compareTo(stockQuantity().subtract(initialStock)));
        assertEquals(0, approvedQuantity.compareTo(jdbc.queryForObject(
                "SELECT received_quantity FROM purchase_items WHERE id = ? AND shop_id = ?", BigDecimal.class,
                purchaseItemId, shop.getId())));
        assertEquals(1L, jdbc.queryForObject("SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND purchase_item_id = ? "
                + "AND movement_type = 'PURCHASE' AND quantity_delta = ?", Long.class, shop.getId(), purchaseItemId, approvedQuantity));
        assertEquals(0, approvedQuantity.compareTo(jdbc.queryForObject("SELECT quantity FROM inventory_batches "
                + "WHERE shop_id = ? AND purchase_item_id = ? AND batch_number = ?", BigDecimal.class,
                shop.getId(), purchaseItemId, "E2E-" + product.getSku())));
        assertEquals("RECEIVED", jdbc.queryForObject("SELECT status FROM purchases WHERE id = ? AND shop_id = ?",
                String.class, purchaseId, shop.getId()));
    }

    private JsonNode requestLiveProcurement() throws Exception {
        String body = mockMvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"leadTimeDays":2,"horizonDays":7,"availableBudget":100,
                                 "marketArea":"Sarjapur"}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body);
    }

    private JsonNode recommendation(JsonNode response, Long productId) {
        for (JsonNode recommendation : response.path("recommendations")) {
            if (recommendation.path("product_id").asLong() == productId) return recommendation;
        }
        throw new AssertionError("No procurement recommendation for product " + productId);
    }

    private BigDecimal stockQuantity() {
        return jdbc.queryForObject("SELECT COALESCE(SUM(quantity_delta), 0) FROM stock_movements "
                + "WHERE shop_id = ? AND product_id = ?", BigDecimal.class, shop.getId(), product.getId());
    }

    private void recordFestivalHistoryDay(LocalDate day, Product unlinkedProduct,
            int linkedQuantity, int unlinkedQuantity) {
        Instant soldAt = day.atTime(12, 0).atZone(ZoneId.of(shop.getTimezone())).toInstant();
        BigDecimal total = BigDecimal.valueOf((linkedQuantity + unlinkedQuantity) * 10L);
        Sale sale = sales.save(new Sale(shop, soldAt, total, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, total, "CASH"));
        saleItems.save(new SaleItem(shop, sale, product, 1, BigDecimal.valueOf(linkedQuantity), product.getUnit(),
                BigDecimal.TEN, BigDecimal.valueOf(linkedQuantity * 10L), new BigDecimal("3.0000")));
        saleItems.save(new SaleItem(shop, sale, unlinkedProduct, 2, BigDecimal.valueOf(unlinkedQuantity),
                unlinkedProduct.getUnit(), BigDecimal.TEN, BigDecimal.valueOf(unlinkedQuantity * 10L),
                new BigDecimal("3.0000")));
    }

    private String token() {
        Instant now = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(JwtTokenService.ISSUER)
                        .subject(owner.getId().toString())
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(600))
                        .claim("email", owner.getEmail())
                        .claim("shop_id", shop.getId())
                        .build())).getTokenValue();
    }
}
