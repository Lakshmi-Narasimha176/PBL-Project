package com.smartstock.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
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

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class ShopProfileMySqlIntegrationTest {
    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;

    private Shop shop;
    private Shop otherShop;
    private ShopOwner owner;
    private ShopOwner otherOwner;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Profile shop " + suffix, "Old address"));
        otherShop = shops.save(new Shop("Foreign profile shop " + suffix, "Foreign address"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "profile-" + suffix + "@example.test", "not-used"));
        otherOwner = owners.saveAndFlush(new ShopOwner(otherShop, "Foreign " + suffix,
                "foreign-profile-" + suffix + "@example.test", "not-used"));
    }

    @Test
    void persistsProfileAcrossReadsAndKeepsOtherShopDataIsolated() throws Exception {
        String updatedEmail = "updated-" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
        mockMvc.perform(put("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopName":"Persisted Shop","ownerName":"Persisted Owner",
                                 "phoneNumber":"9876543210","emailAddress":"%s",
                                 "shopCategory":"Grocery","fullAddress":"10 Market Road",
                                 "city":"Pune","state":"Maharashtra","pinCode":"411001"}
                                """.formatted(updatedEmail)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopName").value("Persisted Shop"));

        mockMvc.perform(get("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(owner, shop)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Persisted Owner"))
                .andExpect(jsonPath("$.emailAddress").value(updatedEmail))
                .andExpect(jsonPath("$.fullAddress").value("10 Market Road"))
                .andExpect(jsonPath("$.city").value("Pune"));

        mockMvc.perform(get("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(otherOwner, otherShop)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopName").value(otherShop.getName()))
                .andExpect(jsonPath("$.emailAddress").value(otherOwner.getEmail()));

        assertEquals("Persisted Shop", jdbc.queryForObject(
                "SELECT name FROM shops WHERE id = ?", String.class, shop.getId()));
        assertEquals("10 Market Road", jdbc.queryForObject(
                "SELECT location FROM shops WHERE id = ?", String.class, shop.getId()));
        assertEquals("Grocery", jdbc.queryForObject(
                "SELECT shop_category FROM shops WHERE id = ?", String.class, shop.getId()));
        assertEquals("9876543210", jdbc.queryForObject(
                "SELECT phone_number FROM shops WHERE id = ?", String.class, shop.getId()));
        assertEquals("Pune", jdbc.queryForObject(
                "SELECT city FROM shops WHERE id = ?", String.class, shop.getId()));
        assertEquals(updatedEmail, jdbc.queryForObject(
                "SELECT email FROM shop_owners WHERE id = ?", String.class, owner.getId()));
        assertEquals(otherShop.getName(), jdbc.queryForObject(
                "SELECT name FROM shops WHERE id = ?", String.class, otherShop.getId()));
    }

    @Test
    void rejectsEmailAlreadyOwnedByAnotherShop() throws Exception {
        mockMvc.perform(put("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(owner, shop))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopName":"Changed","ownerName":"Owner","phoneNumber":"9876543210",
                                 "emailAddress":"%s","shopCategory":"","fullAddress":"Address",
                                 "city":"Pune","state":"Maharashtra","pinCode":"411001"}
                                """.formatted(otherOwner.getEmail())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));

        assertEquals(shop.getName(), jdbc.queryForObject(
                "SELECT name FROM shops WHERE id = ?", String.class, shop.getId()));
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
