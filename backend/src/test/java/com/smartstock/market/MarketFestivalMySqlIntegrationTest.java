package com.smartstock.market;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.Product;
import com.smartstock.entities.FestivalEvent;
import com.smartstock.entities.Sale;
import com.smartstock.entities.SaleItem;
import com.smartstock.repositories.MarketPriceRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.FestivalEventRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.SaleItemRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.math.BigDecimal;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class MarketFestivalMySqlIntegrationTest {
    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired MarketPriceRepository marketPrices;
    @Autowired ProductRepository products;
    @Autowired FestivalEventRepository festivalEvents;
    @Autowired SaleRepository sales;
    @Autowired SaleItemRepository saleItems;

    private Shop shop;
    private Shop otherShop;
    private ShopOwner owner;
    private ShopOwner otherOwner;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Festival market shop " + suffix, "Test address"));
        otherShop = shops.save(new Shop("Other market shop " + suffix, "Other address"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "market-owner-" + suffix + "@example.test", "not-used"));
        otherOwner = owners.saveAndFlush(new ShopOwner(otherShop, "Other owner " + suffix,
                "market-other-" + suffix + "@example.test", "not-used"));
    }

    @Test
    void festivalLifecyclePersistsInclusiveDatesAndEnforcesShopIsolation() throws Exception {
        String first = """
                {"name":"Local fair","startDate":"2030-01-10","endDate":"2030-01-12",
                 "demandUplift":1.5,"notes":"Initial event"}
                """;
        String id = mockMvc.perform(post("/api/v1/festivals")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON).content(first))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Local fair"))
                .andReturn().getResponse().getContentAsString();
        long eventId = objectMapper.readTree(id).path("id").asLong();

        mockMvc.perform(get("/api/v1/festivals/overlapping")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .param("from", "2030-01-12").param("to", "2030-01-12"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(eventId));
        mockMvc.perform(get("/api/v1/festivals")
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());

        mockMvc.perform(put("/api/v1/festivals/{id}", eventId)
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Changed","startDate":"2030-01-10","endDate":"2030-01-12",
                                 "demandUplift":2,"notes":"Foreign edit"}
                                """))
                .andExpect(status().isNotFound());

        mockMvc.perform(put("/api/v1/festivals/{id}", eventId)
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Updated fair","startDate":"2030-01-10","endDate":"2030-01-13",
                                 "demandUplift":2,"notes":"Updated event"}
                                """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Updated fair"));
        mockMvc.perform(get("/api/v1/festivals")
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].notes").value("Updated event"));
        mockMvc.perform(delete("/api/v1/festivals/{id}", eventId)
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/festivals")
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void marketPricesPersistAndRemainShopScoped() throws Exception {
        String body = """
                {"commodity":"Tomato","marketArea":"Sarjapur","marketName":"Sarjapur APMC",
                 "price":32.5,"unit":"kg","priceDate":"%s","source":"Manual integration test"}
                """.formatted(LocalDate.now().minusDays(1));
        mockMvc.perform(post("/api/v1/market-prices")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commodity").value("Tomato"))
                .andExpect(jsonPath("$.source").value("Manual integration test"));

        mockMvc.perform(get("/api/v1/market-prices")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .param("commodity", "Tomato").param("marketArea", "Sarjapur"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].marketName").value("Sarjapur APMC"))
                .andExpect(jsonPath("$[0].price").value(32.5));
        mockMvc.perform(get("/api/v1/market-prices")
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop))
                        .param("commodity", "Tomato").param("marketArea", "Sarjapur"))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        assertEquals(1, marketPrices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                shop.getId(), "Tomato", "Sarjapur").size());
        assertEquals(0, marketPrices.findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(
                otherShop.getId(), "Tomato", "Sarjapur").size());
    }

    @Test
    void productFestivalEventsRequireShopOwnedProductsAndRemainTenantScoped() throws Exception {
        Product product = products.save(new Product(shop, "Festival rice " + UUID.randomUUID(),
                "FEST-RICE-" + UUID.randomUUID(), "Food", "kg", new java.math.BigDecimal("10.0000"),
                new java.math.BigDecimal("15.0000"), new java.math.BigDecimal("2.0000")));
        String eventBody = """
                {"eventName":"Ugadi","state":"Karnataka","city":"Bengaluru",
                 "startDate":"2030-04-01","endDate":"2030-04-01","productIds":[%d]}
                """.formatted(product.getId());
        String eventJson = mockMvc.perform(post("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON).content(eventBody))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.productIds[0]").value(product.getId()))
                .andReturn().getResponse().getContentAsString();
        long eventId = objectMapper.readTree(eventJson).path("id").asLong();

        mockMvc.perform(get("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop)))
                .andExpect(status().isOk()).andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/v1/festival-events/{id}/analysis", eventId)
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop)))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody.replace("[%d]".formatted(product.getId()), "[]")))
                .andExpect(status().isBadRequest());
        Product foreignProduct = products.save(new Product(otherShop, "Foreign festival rice " + UUID.randomUUID(),
                "FOREIGN-FEST-RICE-" + UUID.randomUUID(), "Food", "kg", new java.math.BigDecimal("10.0000"),
                new java.math.BigDecimal("15.0000"), new java.math.BigDecimal("2.0000")));
        mockMvc.perform(post("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(eventBody.replace("[%d]".formatted(product.getId()),
                                "[%d]".formatted(foreignProduct.getId()))))
                .andExpect(status().isNotFound());
    }

    @Test
    void festivalRecommendationUsesObservedMultiDaySalesAndRequiresTwoPriorOccurrences() throws Exception {
        Product product = products.save(new Product(shop, "Festival history rice " + UUID.randomUUID(),
                "FEST-HISTORY-" + UUID.randomUUID(), "Food", "kg", new BigDecimal("10.0000"),
                new BigDecimal("15.0000"), new BigDecimal("2.0000")));
        LocalDate targetStart = LocalDate.of(2027, 5, 1);
        long targetId = objectMapper.readTree(mockMvc.perform(post("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "eventName", "Vesak market period", "state", "Karnataka", "city", "Bengaluru",
                                "startDate", targetStart.toString(), "endDate", targetStart.plusDays(2).toString(),
                                "productIds", java.util.List.of(product.getId())))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("id").asLong();

        addObservedOccurrence(product, 2026);
        mockMvc.perform(get("/api/v1/festival-events/{id}/analysis", targetId)
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSufficiency").value("INSUFFICIENT_HISTORY"))
                .andExpect(jsonPath("$.products[0].direction").value("INSUFFICIENT_HISTORY"))
                .andExpect(jsonPath("$.products[0].historicalOccurrencesUsed").value(1));

        addObservedOccurrence(product, 2025);
        addObservedOccurrence(product, 2024);
        mockMvc.perform(get("/api/v1/festival-events/{id}/analysis", targetId)
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataSufficiency").value("SUFFICIENT"))
                .andExpect(jsonPath("$.historicalOccurrencesUsed").value(3))
                .andExpect(jsonPath("$.products[0].normalDailyQuantity").value(1.0))
                .andExpect(jsonPath("$.products[0].eventDailyQuantity").value(3.0))
                .andExpect(jsonPath("$.products[0].demandChangePercent").value(200.0))
                .andExpect(jsonPath("$.products[0].direction").value("INCREASE"))
                .andExpect(jsonPath("$.products[0].suggestedAdditionalQuantity").value(6.0))
                .andExpect(jsonPath("$.products[0].confidence").value("medium"));
    }

    private void addObservedOccurrence(Product product, int year) {
        LocalDate start = LocalDate.of(year, 5, 1);
        FestivalEvent event = festivalEvents.save(new FestivalEvent(shop, "Vesak market period", "Karnataka", "Bengaluru",
                start, start.plusDays(1), Set.of(product.getId())));
        assertEquals("Vesak market period", event.getName());
        saveObservedSale(product, start.minusDays(28), new BigDecimal("28.0000"));
        saveObservedSale(product, start, new BigDecimal("3.0000"));
        saveObservedSale(product, start.plusDays(1), new BigDecimal("3.0000"));
    }

    private void saveObservedSale(Product product, LocalDate date, BigDecimal quantity) {
        Instant soldAt = date.atTime(12, 0).atZone(ZoneId.of("Asia/Kolkata")).toInstant();
        BigDecimal lineTotal = quantity.multiply(new BigDecimal("15.0000")).setScale(4);
        Sale sale = sales.save(new Sale(shop, soldAt, lineTotal));
        saleItems.save(new SaleItem(shop, sale, product, 1, quantity, "kg", new BigDecimal("15.0000"), lineTotal));
    }

    private String token(ShopOwner account, Shop scope) {
        Instant now = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer(JwtTokenService.ISSUER).subject(account.getId().toString())
                        .issuedAt(now).expiresAt(now.plusSeconds(600)).claim("email", account.getEmail())
                        .claim("shop_id", scope.getId()).build())).getTokenValue();
    }
}
