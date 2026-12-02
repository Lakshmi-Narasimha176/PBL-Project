package com.smartstock.sales;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import com.smartstock.inventory.InsufficientStockException;
import com.smartstock.products.ProductNotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SalesController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class SalesControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private SalesService salesService;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void unauthenticatedSalesEndpointsAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/sales")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":7,"quantity":1,"unitPrice":10}],"discountAmount":0,"taxRate":0}
                                """))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/sales")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/sales/41")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/sales/summary")
                        .queryParam("from", "2026-12-01T00:00:00Z")
                        .queryParam("to", "2026-12-02T00:00:00Z"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createSaleReturnsCreatedAndUsesAuthenticatedPrincipal() throws Exception {
        SaleResponse response = new SaleResponse(
                41L,
                Instant.parse("2026-12-01T10:00:00Z"),
                new BigDecimal("50.0000"),
                new BigDecimal("5.0000"),
                new BigDecimal("5.0000"),
                new BigDecimal("2.2500"),
                new BigDecimal("47.2500"),
                "CASH",
                List.of(new SaleResponse.Item(
                        7L, "Rice", 1, new BigDecimal("2"), "kg", new BigDecimal("25.00"), new BigDecimal("50.00"))));
        when(salesService.create(eq(OWNER), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopId":999,"items":[{"productId":7,"quantity":2,"unitPrice":25.00}],
                                 "discountAmount":5.00,"taxRate":5.00,"paymentMethod":"CASH"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(41))
                .andExpect(jsonPath("$.totalAmount").value(47.25))
                .andExpect(jsonPath("$.paymentMethod").value("CASH"))
                .andExpect(jsonPath("$.items[0].productName").value("Rice"));

        verify(salesService).create(eq(OWNER), any(SaleRequest.class));
    }

    @Test
    void createSaleRejectsInvalidAndOverflowingPayloadsWithBadRequest() throws Exception {
        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[],"discountAmount":-1,"taxRate":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.items").exists())
                .andExpect(jsonPath("$.fieldErrors.discountAmount").exists());

        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":7,"quantity":999999999999999,"unitPrice":2}],
                                 "discountAmount":0,"taxRate":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":7,"quantity":900000000000000,"unitPrice":1}],
                                 "discountAmount":0,"taxRate":200}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verify(salesService, never()).create(any(), any());
    }

    @Test
    void missingOrInvalidQueryParametersAndNonNumericSaleIdReturnBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/sales/summary")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .queryParam("from", "not-an-instant")
                        .queryParam("to", "2026-12-02T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/v1/sales/not-a-number")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

        mockMvc.perform(get("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .queryParam("from", "2026-12-01T00:00:00Z"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SALE"));
    }

    @Test
    void domainExceptionsMapToExpectedProblemDetailsStatuses() throws Exception {
        when(salesService.get(OWNER, 999L)).thenThrow(new SaleNotFoundException());
        mockMvc.perform(get("/api/v1/sales/999")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SALE_NOT_FOUND"));

        when(salesService.create(eq(OWNER), any())).thenThrow(new ProductNotFoundException());
        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":99,"quantity":1,"unitPrice":10}],"discountAmount":0,"taxRate":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

        when(salesService.create(eq(OWNER), any())).thenThrow(new InsufficientStockException());
        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":7,"quantity":99,"unitPrice":10}],"discountAmount":0,"taxRate":0}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));

        when(salesService.create(eq(OWNER), any())).thenThrow(new InvalidSaleException("Discount cannot exceed subtotal."));
        mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"items":[{"productId":7,"quantity":1,"unitPrice":10}],"discountAmount":15,"taxRate":0}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_SALE"));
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
}
