package com.smartstock.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class ReportsMySqlIntegrationTest {
    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired ProductRepository products;
    @Autowired SupplierRepository suppliers;
    @Autowired StockMovementRepository movements;

    private Shop shop;
    private Shop otherShop;
    private ShopOwner owner;
    private ShopOwner otherOwner;
    private Product product;
    private Supplier supplier;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Reports integration " + suffix, "Test"));
        otherShop = shops.save(new Shop("Foreign reports integration " + suffix, "Test"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "reports-" + suffix + "@example.test", "not-used"));
        otherOwner = owners.saveAndFlush(new ShopOwner(otherShop, "Foreign " + suffix,
                "foreign-reports-" + suffix + "@example.test", "not-used"));
        product = products.save(new Product(shop, "Report product " + suffix, "RPT-" + suffix, "Food", "each",
                new BigDecimal("3.0000"), new BigDecimal("10.0000"), new BigDecimal("10.0000")));
        supplier = suppliers.save(new Supplier(shop, "Report supplier " + suffix));
        movements.save(new StockMovement(shop, product, StockMovementType.OPENING,
                new BigDecimal("10.0000"), product.getUnit(), null, null, "Report integration opening"));
    }

    @Test
    void reportApiAggregatesReconcileWithMysqlAndRemainShopScoped() throws Exception {
        String ownerToken = token(owner, shop);
        String foreignToken = token(otherOwner, otherShop);
        Instant now = Instant.now();
        Instant from = now.minusSeconds(86_400);
        Instant to = now.plusSeconds(86_400);
        String saleBody = """
                {"items":[{"productId":%d,"quantity":"2.0000","unitPrice":"10.0000"}],
                 "discountAmount":"1.0000","taxRate":"5.0000","paymentMethod":"CASH"}
                """.formatted(product.getId());
        MvcResult saleResult = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saleBody))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode sale = objectMapper.readTree(saleResult.getResponse().getContentAsString());
        long saleId = sale.path("id").asLong();

        String purchaseBody = """
                {"supplierId":%d,"purchasedAt":"%s","invoiceNumber":"RPT-%s",
                 "invoiceDate":"2026-01-01","paymentStatus":"UNPAID","paymentMethod":"BANK",
                 "notes":"report integration","additionalCharges":"0.0000",
                 "items":[{"productId":%d,"quantity":"4.0000","unitCost":"2.0000",
                   "discountAmount":"0.0000","taxRate":"0.0000"}]}
                """.formatted(supplier.getId(), Instant.now(), UUID.randomUUID().toString().substring(0, 8),
                product.getId());
        MvcResult purchaseResult = mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchaseBody))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode purchase = objectMapper.readTree(purchaseResult.getResponse().getContentAsString());
        long purchaseId = purchase.path("id").asLong();

        mockMvc.perform(post("/api/v1/purchases/{id}/order", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ORDERED"));

        String draftBody = """
                {"supplierId":%d,"purchasedAt":"%s","invoiceNumber":"DRAFT-%s",
                 "invoiceDate":"2026-01-01","paymentStatus":"UNPAID","paymentMethod":"BANK",
                 "notes":"draft excluded from expenditure","additionalCharges":"0.0000",
                 "items":[{"productId":%d,"quantity":"3.0000","unitCost":"2.0000",
                   "discountAmount":"0.0000","taxRate":"0.0000"}]}
                """.formatted(supplier.getId(), Instant.now(), UUID.randomUUID().toString().substring(0, 8),
                product.getId());
        mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(draftBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"));

        BigDecimal sqlRevenue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM sales WHERE shop_id = ? AND sold_at >= ? AND sold_at < ?",
                BigDecimal.class, shop.getId(), from, to);
        BigDecimal sqlPurchaseTotal = jdbc.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM purchases "
                        + "WHERE shop_id = ? AND status NOT IN ('CANCELLED', 'DRAFT') "
                        + "AND purchased_at >= ? AND purchased_at < ?",
                BigDecimal.class, shop.getId(), from, to);
        BigDecimal sqlProductRevenue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(line_total), 0) FROM sale_items "
                        + "WHERE shop_id = ? AND sale_id = ?",
                BigDecimal.class, shop.getId(), saleId);
        assertEquals(0, new BigDecimal("19.9500").compareTo(sqlRevenue));
        assertEquals(0, new BigDecimal("8.0000").compareTo(sqlPurchaseTotal));
        assertEquals(0, new BigDecimal("20.0000").compareTo(sqlProductRevenue));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sales WHERE id = ? AND shop_id = ?", Long.class, saleId, shop.getId()));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchases WHERE id = ? AND shop_id = ? AND supplier_id = ?",
                Long.class, purchaseId, shop.getId(), supplier.getId()));

        mockMvc.perform(get("/api/v1/reports")
                        .header("Authorization", "Bearer " + ownerToken)
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sales.revenue").value(sqlRevenue.doubleValue()))
                .andExpect(jsonPath("$.sales.transactionCount").value(1))
                .andExpect(jsonPath("$.sales.byPaymentMethod[0].method").value("CASH"))
                .andExpect(jsonPath("$.sales.byPaymentMethod[0].amount").value(sqlRevenue.doubleValue()))
                .andExpect(jsonPath("$.sales.bestSellers[0].quantity").value(2.0))
                .andExpect(jsonPath("$.sales.bestSellers[0].revenue").value(sqlProductRevenue.doubleValue()))
                .andExpect(jsonPath("$.purchases.expenditure").value(sqlPurchaseTotal.doubleValue()))
                .andExpect(jsonPath("$.purchases.purchaseCount").value(1))
                .andExpect(jsonPath("$.purchases.bySupplier[0].supplier").value(supplier.getName()))
                .andExpect(jsonPath("$.purchases.bySupplier[0].amount").value(sqlPurchaseTotal.doubleValue()))
                .andExpect(jsonPath("$.costOfGoodsSoldAvailable").value(true));

        mockMvc.perform(get("/api/v1/reports")
                        .header("Authorization", "Bearer " + foreignToken)
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sales.revenue").value(0))
                .andExpect(jsonPath("$.sales.transactionCount").value(0))
                .andExpect(jsonPath("$.purchases.expenditure").value(0))
                .andExpect(jsonPath("$.purchases.purchaseCount").value(0));
    }

    @Test
    void reportDoesNotRepresentUnknownLegacyCostAsZero() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        Product unknownCost = products.save(new Product(shop, "Unknown cost " + suffix, "UNKNOWN-" + suffix,
                null, "each", null, new BigDecimal("10.0000"), BigDecimal.ZERO));
        movements.save(new StockMovement(shop, unknownCost, StockMovementType.OPENING,
                BigDecimal.ONE, unknownCost.getUnit(), null, null, "Unknown-cost report test"));

        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[{\"productId\":" + unknownCost.getId()
                                + ",\"quantity\":\"1.0000\",\"unitPrice\":\"10.0000\"}],"
                                + "\"discountAmount\":\"0.0000\",\"taxRate\":\"0.0000\",\"paymentMethod\":\"CASH\"}"))
                .andExpect(status().isCreated());

        Instant from = Instant.now().minusSeconds(60);
        Instant to = Instant.now().plusSeconds(60);
        MvcResult reportResult = mockMvc.perform(get("/api/v1/reports")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .param("from", from.toString())
                        .param("to", to.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.costOfGoodsSoldAvailable").value(false))
                .andReturn();
        JsonNode cogs = objectMapper.readTree(reportResult.getResponse().getContentAsString())
                .path("profitAndLoss").path("costOfGoodsSold");
        assertTrue(cogs.isNull() || cogs.isMissingNode(),
                "unknown cost must be represented as unavailable, never as zero");
    }

    private String token(ShopOwner account, Shop scope) {
        Instant now = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(JwtTokenService.ISSUER)
                        .subject(account.getId().toString())
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(600))
                        .claim("email", account.getEmail())
                        .claim("shop_id", scope.getId())
                        .build())).getTokenValue();
    }
}
