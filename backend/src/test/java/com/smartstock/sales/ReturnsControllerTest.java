package com.smartstock.sales;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnItem;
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

@WebMvcTest(ReturnsController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class ReturnsControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtEncoder jwtEncoder;
    @MockitoBean private ReturnService returnService;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/returns")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/refunds")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/sales/41/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullReturn":true,"reason":"Defective"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createReturnSupportsIdempotencyHeaderAndMapsConflictAndErrors() throws Exception {
        var tx = new ReturnDtos.RefundTransactionResponse(
                88L, 41L, 12L, 10L, new BigDecimal("50.0000"), "UPI",
                SaleReturn.ReturnStatus.SETTLED, "Damaged seal", "RRN-88", "idem-abc",
                Instant.parse("2026-12-15T10:00:00Z"), 10L, Instant.parse("2026-12-15T10:00:00Z"),
                null, null, 10L, Instant.parse("2026-12-15T10:00:00Z"));
        var res = new ReturnDtos.SaleReturnResponse(
                12L, 41L, 10L, SaleReturn.ReturnType.FULL, SaleReturn.ReturnStatus.SETTLED,
                "Damaged seal", null, new BigDecimal("50.0000"), BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("50.0000"), new BigDecimal("35.0000"), true, "idem-abc",
                10L, Instant.now(), null, null, null, 10L, Instant.now(), Instant.now(),
                List.of(new ReturnDtos.ReturnItemResponse(
                        1L, 5L, 7L, "Rice", BigDecimal.ONE, "kg", new BigDecimal("50.0000"),
                        new BigDecimal("50.0000"), BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("50.0000"),
                        SaleReturnItem.ReturnCondition.SALEABLE, SaleReturnItem.ReturnDisposition.RESTOCKED,
                        BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("35.0000"), true, List.of())),
                tx);

        when(returnService.createReturn(eq(OWNER), eq(41L), any(), eq("idem-abc"))).thenReturn(res);

        mockMvc.perform(post("/api/v1/sales/41/returns")
                        .header("Authorization", "Bearer " + token())
                        .header("Idempotency-Key", "idem-abc")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullReturn":true,"reason":"Damaged seal","paymentMethod":"UPI","externalReference":"RRN-88"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.status").value("SETTLED"))
                .andExpect(jsonPath("$.refundTransaction.externalReference").value("RRN-88"));

        when(returnService.createReturn(eq(OWNER), eq(41L), any(), eq("idem-conflict")))
                .thenThrow(new IdempotencyConflictException("Key reused for different payload."));
        mockMvc.perform(post("/api/v1/sales/41/returns")
                        .header("Authorization", "Bearer " + token())
                        .header("Idempotency-Key", "idem-conflict")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullReturn":true,"reason":"Different"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_CONFLICT"));

        when(returnService.createReturn(eq(OWNER), eq(99L), any(), any()))
                .thenThrow(new InvalidReturnException("Cannot return more than sold."));
        mockMvc.perform(post("/api/v1/sales/99/returns")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullReturn":true,"reason":"Over return"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RETURN"));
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
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
