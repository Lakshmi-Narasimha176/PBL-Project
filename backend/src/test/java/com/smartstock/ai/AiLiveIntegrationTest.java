package com.smartstock.ai;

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
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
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
    @Autowired JwtEncoder jwtEncoder;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired ProductRepository products;
    @Autowired StockMovementRepository movements;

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
                .andExpect(jsonPath("$.model_or_rule").value("baseline_recent_average"))
                .andExpect(jsonPath("$.accuracy_status").value("unvalidated_predictive_accuracy"))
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
                .andExpect(jsonPath("$.recommendations[0].suggested_quantity").value(2.6666));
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
