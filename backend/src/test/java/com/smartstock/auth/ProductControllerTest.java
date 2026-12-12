package com.smartstock.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import com.smartstock.inventory.InventoryService;
import com.smartstock.inventory.StockMovementResponse;
import com.smartstock.products.CreateProductRequest;
import com.smartstock.products.ProductCatalogService;
import com.smartstock.products.ProductController;
import com.smartstock.products.ProductNotFoundException;
import com.smartstock.products.ProductResponse;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest({ProductController.class, com.smartstock.inventory.InventoryController.class})
@Import({SecurityConfig.class, JwtConfiguration.class})
class ProductControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private ProductCatalogService productCatalogService;

    @MockitoBean
    private InventoryService inventoryService;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void productEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listUsesAuthenticatedShopForSearch() throws Exception {
        when(productCatalogService.listProducts(eq(OWNER), eq("rice"))).thenReturn(List.of(product()));

        mockMvc.perform(get("/api/v1/products")
                        .queryParam("search", "rice")
                        .queryParam("shopId", "200")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Rice"))
                .andExpect(jsonPath("$[0].currentStock").value(12.5));

        verify(productCatalogService).listProducts(OWNER, "rice");
    }

    @Test
    void productCreationDoesNotAcceptClientShopScopeAndValidatesPurchasePrice() throws Exception {
        when(productCatalogService.createProduct(eq(OWNER), any())).thenReturn(product());

        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopId":200,"name":"Rice","sku":"RICE-1","category":"Pantry","unit":"kg",
                                 "purchasePrice":2.5,"sellingPrice":null,"lowStockThreshold":2,"openingStock":12.5}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.shopId").doesNotExist())
                .andExpect(jsonPath("$.currentStock").value(12.5));

        verify(productCatalogService).createProduct(eq(OWNER), any(CreateProductRequest.class));
        mockMvc.perform(post("/api/v1/products")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rice","unit":"kg","lowStockThreshold":0,"openingStock":0}
                                """))
                .andExpect(status().isBadRequest());
        verify(productCatalogService, times(1)).createProduct(eq(OWNER), any(CreateProductRequest.class));
    }

    @Test
    void productNotFoundForAuthenticatedShopReturnsNotFound() throws Exception {
        when(productCatalogService.getProduct(OWNER, 999L)).thenThrow(new ProductNotFoundException());

        mockMvc.perform(get("/api/v1/products/999")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
    }

    @Test
    void adjustmentEndpointUsesAuthenticatedPrincipal() throws Exception {
        when(inventoryService.adjustStock(eq(OWNER), eq(7L), any())).thenReturn(new StockMovementResponse(
                40L, 7L, com.smartstock.entities.StockMovementType.ADJUSTMENT,
                BigDecimal.ONE, "kg", "Stock count", Instant.parse("2026-11-22T00:00:00Z")));

        mockMvc.perform(post("/api/v1/inventory/products/7/adjustments")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantityDelta":1,"reason":"Stock count"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.reason").value("Stock count"));

        verify(inventoryService).adjustStock(eq(OWNER), eq(7L), any());
    }

    private String token() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("smartstock-api")
                .subject("10")
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(600))
                .claim("email", "owner@example.com")
                .claim("shop_id", 100)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
    }

    private static ProductResponse product() {
        return new ProductResponse(
                7L, "Rice", "RICE-1", "Pantry", null, "kg", new BigDecimal("2.50"), null,
                new BigDecimal("2"), true, new BigDecimal("12.5"), false);
    }
}
