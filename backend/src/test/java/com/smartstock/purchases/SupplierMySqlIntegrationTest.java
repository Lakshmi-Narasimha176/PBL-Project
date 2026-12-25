package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.Supplier;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.SupplierRepository;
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
class SupplierMySqlIntegrationTest {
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
    @Autowired SupplierRepository suppliers;

    private Shop shop;
    private Shop otherShop;
    private ShopOwner owner;
    private ShopOwner otherOwner;
    private Supplier foreignSupplier;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Supplier integration " + suffix, "Test"));
        otherShop = shops.save(new Shop("Foreign supplier integration " + suffix, "Test"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "supplier-" + suffix + "@example.test", "not-used"));
        otherOwner = owners.saveAndFlush(new ShopOwner(otherShop, "Foreign " + suffix,
                "foreign-supplier-" + suffix + "@example.test", "not-used"));
        foreignSupplier = suppliers.save(new Supplier(otherShop, "Foreign vendor " + suffix));
    }

    @Test
    void supplierCrudHistoryValidationUniquenessAndOwnershipAreDatabaseVerified() throws Exception {
        String ownerToken = token(owner, shop);
        String foreignToken = token(otherOwner, otherShop);
        String create = supplierRequest("Primary vendor");

        MvcResult createdResult = mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(create))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Primary vendor"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn();
        JsonNode created = objectMapper.readTree(createdResult.getResponse().getContentAsString());
        long id = created.path("id").asLong();

        mockMvc.perform(get("/api/v1/suppliers/{id}", id)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.emailAddress").value("vendor@example.test"));
        mockMvc.perform(get("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(get("/api/v1/suppliers/{id}/purchases", id)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(create))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_SUPPLIER"));
        mockMvc.perform(post("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"","contactPerson":"","phoneNumber":"123",
                                 "emailAddress":"invalid","city":"","state":"","pinCode":"12345"}
                                """))
                .andExpect(status().isBadRequest());

        mockMvc.perform(put("/api/v1/suppliers/{id}", id)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(supplierRequest("Updated vendor")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated vendor"));
        mockMvc.perform(patch("/api/v1/suppliers/{id}/status", id)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        mockMvc.perform(get("/api/v1/suppliers")
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(foreignSupplier.getId()));
        mockMvc.perform(get("/api/v1/suppliers/{id}", foreignSupplier.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isNotFound());

        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM suppliers WHERE id = ? AND shop_id = ? AND name = ? AND active = FALSE",
                Long.class, id, shop.getId(), "Updated vendor"));
        assertEquals(0L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM suppliers WHERE id = ? AND shop_id = ?",
                Long.class, id, otherShop.getId()));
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

    private static String supplierRequest(String name) {
        return """
                {"name":"%s","contactPerson":"Vendor Contact","phoneNumber":"9876543210",
                 "emailAddress":"vendor@example.test","fullAddress":"10 Supplier Road",
                 "city":"Pune","state":"Maharashtra","pinCode":"411001",
                 "productsSupplied":"Rice","paymentTerms":"NET_30","additionalNotes":"Verified"}
                """.formatted(name);
    }
}
