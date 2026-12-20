package com.smartstock.ai;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.entities.*;
import com.smartstock.repositories.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.*;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_TEST_AI_URL", matches = ".+")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class ProcurementOpportunityMySqlIntegrationTest {
    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
        registry.add("smartstock.ai.base-url", () -> System.getenv("SMARTSTOCK_TEST_AI_URL"));
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JwtEncoder encoder;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired ProductRepository products;
    @Autowired SupplierRepository suppliers;
    @Autowired StockMovementRepository movements;
    @Autowired InventoryBatchRepository batches;
    @Autowired SaleRepository sales;
    @Autowired SaleItemRepository saleItems;
    @Autowired MarketPriceRepository prices;
    @Autowired PurchaseRepository purchases;
    @Autowired PurchaseItemRepository purchaseItems;

    Shop shop;
    ShopOwner owner;
    Product product;
    Supplier supplier;
    LocalDate today;
    String token;

    @BeforeEach
    void fixture() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = new Shop("Opportunity " + suffix, "Bengaluru");
        shop.setCity("Bengaluru");
        shop.setState("Karnataka");
        shop.updateMarketProfile("Bengaluru", "Asia/Kolkata");
        shop = shops.save(shop);
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner", "opportunity-" + suffix + "@example.test", "not-used"));
        product = products.save(new Product(shop, "Onion", "ONION-" + suffix, "Food", "kg",
                new BigDecimal("10"), new BigDecimal("15"), new BigDecimal("5")));
        supplier = suppliers.save(new Supplier(shop, "Grower " + suffix));
        today = LocalDate.now(ZoneId.of("Asia/Kolkata"));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING, BigDecimal.ONE,
                "kg", null, null, "Fixture opening"));
        addHistory(3);
        Instant now = Instant.now();
        token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(JwtTokenService.ISSUER).subject(owner.getId().toString())
                        .issuedAt(now).expiresAt(now.plusSeconds(600)).claim("email", owner.getEmail())
                        .claim("shop_id", shop.getId()).build())).getTokenValue();
    }

    private void addHistory(int quantity) {
        for (int i = 1; i <= 35; i++) {
            BigDecimal total = BigDecimal.valueOf(quantity * 15L);
            Sale sale = sales.save(new Sale(shop, today.minusDays(i).atTime(12, 0)
                    .atZone(ZoneId.of("Asia/Kolkata")).toInstant(), total, BigDecimal.ZERO,
                    BigDecimal.ZERO, BigDecimal.ZERO, total, "CASH"));
            saleItems.save(new SaleItem(shop, sale, product, 1, BigDecimal.valueOf(quantity), "kg",
                    new BigDecimal("15"), total, new BigDecimal("10")));
        }
    }

    private JsonNode postJson(String path, Object body, int expectedStatus) throws Exception {
        var result = mvc.perform(post(path).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus)).andReturn();
        String content = result.getResponse().getContentAsString();
        return content.isBlank() ? json.createObjectNode() : json.readTree(content);
    }

    private JsonNode recommend(int budget) throws Exception {
        JsonNode response = postJson("/api/v1/ai/procurement-recommendations",
                java.util.Map.of("horizonDays", 30, "availableBudget", budget, "marketArea", "Bengaluru"), 200);
        for (JsonNode row : response.path("recommendations")) {
            if (row.path("product_id").asLong() == product.getId()) return row;
        }
        throw new AssertionError("Missing product recommendation");
    }

    private BigDecimal stock() {
        return movements.sumQuantityByShopAndProduct(shop.getId(), product.getId());
    }

    private String token(ShopOwner targetOwner, Shop targetShop) {
        Instant now = Instant.now();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(JwtTokenService.ISSUER).subject(targetOwner.getId().toString())
                        .issuedAt(now).expiresAt(now.plusSeconds(600)).claim("email", targetOwner.getEmail())
                        .claim("shop_id", targetShop.getId()).build())).getTokenValue();
    }

    private void assertStock(BigDecimal expected) {
        assertEquals(0, expected.compareTo(stock()));
    }

    private int purchaseCount() {
        return purchases.findAllByShop_IdOrderByPurchasedAtDesc(shop.getId()).size();
    }

    private int saleCount() {
        return sales.findAllByShop_IdOrderBySoldAtDesc(shop.getId()).size();
    }

    private int movementCount() {
        return movements.findAllByShop_IdAndProduct_IdOrderByCreatedAtDescIdDesc(shop.getId(), product.getId()).size();
    }

    private void price(int daysAgo, String value) {
        prices.save(new MarketPrice(shop, "Onion", "Bengaluru", "Bengaluru APMC",
                new BigDecimal(value), "kg", today.minusDays(daysAgo), "Fixture feed", Instant.now()));
    }

    private void adjust(int quantity) throws Exception {
        postJson("/api/v1/inventory/products/" + product.getId() + "/adjustments",
                java.util.Map.of("quantityDelta", quantity, "reason", "Fixture stock change"), 201);
    }

    private void quote(int price, int lead) throws Exception {
        postJson("/api/v1/supplier-quotes", java.util.Map.of("supplierId", supplier.getId(),
                "productId", product.getId(), "unitPrice", price, "availableQuantity", 500,
                "leadTimeDays", lead, "quoteDate", today.toString(), "validUntil", today.plusDays(5).toString()), 201);
    }

    @Test
    void persistedOpportunityReviewAndOwnerReceipt() throws Exception {
        quote(10, 7);
        int initialMovements = movementCount();
        int initialSales = saleCount();
        JsonNode missing = recommend(1000);
        assertEquals("review", missing.path("opportunity").path("status").asText());
        assertTrue(missing.path("opportunity").path("local_observed_change_percent").isNull());
        price(20, "100");
        JsonNode stale = recommend(1000);
        assertEquals("review", stale.path("opportunity").path("status").asText());
        assertEquals("low", stale.path("opportunity").path("confidence").asText());
        price(5, "100");
        price(0, "110");
        JsonNode baseline = recommend(1000);
        JsonNode opportunity = baseline.path("opportunity");
        assertEquals("consider_early_purchase", opportunity.path("status").asText());
        assertEquals(10.0, opportunity.path("local_observed_change_percent").asDouble(), 0.0001);
        assertEquals("Karnataka", opportunity.path("producing_regions").get(0).asText());
        assertEquals("PIB", baseline.path("news_signals").get(0).path("source").asText());
        assertEquals("https://example.org/onion", baseline.path("news_signals").get(0).path("url").asText());
        assertFalse(baseline.path("news_signals").get(0).path("published_at").asText().isBlank());
        assertTrue(opportunity.path("limitations").toString().contains("causation"));
        BigDecimal proposed = new BigDecimal(baseline.path("suggested_quantity").asText()).setScale(4, RoundingMode.HALF_UP);
        assertTrue(proposed.compareTo(BigDecimal.ONE) > 0);
        assertEquals(0, purchaseCount());
        assertEquals(initialMovements, movementCount());
        assertEquals(initialSales, saleCount());
        assertStock(BigDecimal.ONE);
        assertTrue(batches.findAllByShop_IdAndQuantityGreaterThan(shop.getId(), BigDecimal.ZERO).isEmpty());

        adjust(1000);
        JsonNode stocked = recommend(1000);
        assertEquals("review", stocked.path("opportunity").path("status").asText());
        assertTrue(stocked.path("suggested_quantity").asDouble() < proposed.doubleValue());
        adjust(-1000);
        addHistory(3);
        JsonNode faster = recommend(1000);
        assertTrue(faster.path("forecast_demand").asDouble() > baseline.path("forecast_demand").asDouble());
        quote(8, 2);
        JsonNode cheaper = recommend(1000);
        assertEquals(8, cheaper.path("supplier_quote_price").asInt());
        assertEquals(2, cheaper.path("supplier_lead_time_days").asInt());
        JsonNode constrained = recommend(5);
        assertTrue(constrained.path("suggested_quantity").asDouble() < cheaper.path("suggested_quantity").asDouble());
        assertTrue(constrained.path("expected_cost").asDouble() <= 5.0001);
        assertEquals("review", recommend(0).path("opportunity").path("status").asText());
        batches.save(new InventoryBatch(shop, product, null, "EXPIRY", today.plusDays(5), BigDecimal.ONE, BigDecimal.TEN));
        JsonNode expiring = recommend(1000);
        assertEquals("review", expiring.path("opportunity").path("status").asText());
        assertTrue(expiring.path("opportunity").path("limitations").toString().contains("expiry"));
        assertEquals(0, purchaseCount());
        assertEquals(initialSales + 35, saleCount());
        assertStock(BigDecimal.ONE);
        int beforeReceipt = movementCount();

        // The owner explicitly submits the reviewed quantity and orders the draft.
        var item = java.util.Map.of("productId", product.getId(), "quantity", proposed,
                "unitCost", 8, "discountAmount", 0, "taxRate", 0);
        JsonNode draft = postJson("/api/v1/purchases", java.util.Map.of(
                "supplierId", supplier.getId(), "purchasedAt", Instant.now().toString(),
                "invoiceNumber", "OPP-" + shop.getId(), "paymentStatus", "UNPAID",
                "additionalCharges", 0, "items", java.util.List.of(item)), 201);
        long purchaseId = draft.path("id").asLong();
        long itemId = draft.path("items").get(0).path("id").asLong();
        assertEquals(1, purchaseCount());
        postJson("/api/v1/purchases/" + purchaseId + "/order", java.util.Map.of(), 200);
        assertStock(BigDecimal.ONE);
        String receive = "/api/v1/purchases/" + purchaseId + "/receive";
        postJson(receive, java.util.Map.of("items", java.util.List.of(java.util.Map.of(
                "purchaseItemId", itemId, "receivedQuantity", 1, "batchNumber", "LOT-1",
                "expiryDate", today.plusDays(60).toString()))), 200);
        assertStock(new BigDecimal("2"));
        // A conflicting lot on a partial receipt fails after a movement is attempted.
        postJson(receive, java.util.Map.of("items", java.util.List.of(java.util.Map.of(
                "purchaseItemId", itemId, "receivedQuantity", proposed, "batchNumber", "WRONG-LOT"))), 400);
        assertStock(new BigDecimal("2"));
        assertEquals(beforeReceipt + 1, movementCount());
        assertEquals(0, BigDecimal.ONE.compareTo(batches.findByShop_IdAndPurchaseItemId(shop.getId(), itemId)
                .orElseThrow().getQuantity()));
        var finalReceipt = java.util.Map.of("items", java.util.List.of(java.util.Map.of(
                "purchaseItemId", itemId, "receivedQuantity", proposed, "batchNumber", "LOT-1")));
        postJson(receive, finalReceipt, 200);
        assertStock(BigDecimal.ONE.add(proposed));
        assertEquals(0, proposed.compareTo(batches.findByShop_IdAndPurchaseItemId(shop.getId(), itemId)
                .orElseThrow().getQuantity()));
        postJson(receive, finalReceipt, 200);
        assertStock(BigDecimal.ONE.add(proposed));
        assertEquals(beforeReceipt + 2, movementCount());
        assertEquals("RECEIVED", purchases.findByShop_IdAndId(shop.getId(), purchaseId).orElseThrow().getStatus().name());
        Purchase persistedPurchase = purchases.findByShop_IdAndId(shop.getId(), purchaseId).orElseThrow();
        assertEquals(0, new BigDecimal("320.0000").compareTo(persistedPurchase.getTotalAmount()));
        var persistedItem = purchaseItems.findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(
                shop.getId(), purchaseId).getFirst();
        assertEquals(0, proposed.compareTo(persistedItem.getReceivedQuantity()));
        assertEquals(0, new BigDecimal("8.0000").compareTo(persistedItem.getUnitCost()));
        assertEquals(0, new BigDecimal("8.0000").compareTo(
                batches.findByShop_IdAndPurchaseItemId(shop.getId(), itemId).orElseThrow().getUnitCost()));
        System.out.printf("Opportunity fixture: proposed=%s, stock before=1, partial=2, final=%s; "
                        + "baseline quantity=%s, increased-stock quantity=%s, faster forecast=%s, "
                        + "baseline forecast=%s, budget-limited quantity=%s%n",
                proposed, stock(), baseline.path("suggested_quantity"), stocked.path("suggested_quantity"),
                faster.path("forecast_demand"), baseline.path("forecast_demand"), constrained.path("suggested_quantity"));
    }

    @Test
    void secondShopCannotReadPurchaseInventoryOrRecommendationEvidence() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        JsonNode draft = postJson("/api/v1/purchases", java.util.Map.of(
                "supplierId", supplier.getId(), "purchasedAt", Instant.now().toString(),
                "invoiceNumber", "TENANT-" + suffix, "paymentStatus", "UNPAID",
                "additionalCharges", 0, "items", java.util.List.of(java.util.Map.of(
                        "productId", product.getId(), "quantity", 1, "unitCost", 10,
                        "discountAmount", 0, "taxRate", 0))), 201);
        long purchaseId = draft.path("id").asLong();
        long itemId = draft.path("items").get(0).path("id").asLong();
        postJson("/api/v1/purchases/" + purchaseId + "/order", java.util.Map.of(), 200);
        postJson("/api/v1/purchases/" + purchaseId + "/receive", java.util.Map.of(
                "items", java.util.List.of(java.util.Map.of("purchaseItemId", itemId,
                        "receivedQuantity", 1, "batchNumber", "TENANT-LOT"))), 200);
        assertStock(new BigDecimal("2"));

        Shop foreignShop = shops.save(new Shop("Foreign " + suffix, "Bengaluru"));
        ShopOwner foreignOwner = owners.saveAndFlush(new ShopOwner(foreignShop, "Foreign owner",
                "foreign-opportunity-" + suffix + "@example.test", "not-used"));
        Product foreignProduct = products.save(new Product(foreignShop, "Banana " + suffix,
                "BANANA-" + suffix, "Food", "kg", BigDecimal.ONE, new BigDecimal("3"), BigDecimal.ONE));
        movements.save(new StockMovement(foreignShop, foreignProduct, StockMovementType.OPENING,
                BigDecimal.ONE, "kg", null, null, "Foreign opening"));
        String foreignToken = token(foreignOwner, foreignShop);

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/purchases/{id}", purchaseId)
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isNotFound());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                        "/api/v1/inventory/products/{id}/movements", product.getId())
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/purchases/{id}/receive", purchaseId)
                        .header("Authorization", "Bearer " + foreignToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(java.util.Map.of("items", java.util.List.of(
                                java.util.Map.of("purchaseItemId", itemId, "receivedQuantity", 1)))))
                        )
                .andExpect(status().isNotFound());
        var recommendations = mvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + foreignToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"horizonDays":7,"availableBudget":100}
                                """))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode rows = json.readTree(recommendations).path("recommendations");
        assertEquals(1, rows.size());
        assertEquals(foreignProduct.getId().longValue(), rows.get(0).path("product_id").asLong());
        assertTrue(rows.get(0).path("news_signals").isEmpty());
        assertEquals("RECEIVED", purchases.findByShop_IdAndId(shop.getId(), purchaseId)
                .orElseThrow().getStatus().name());
        assertStock(new BigDecimal("2"));
    }
}
