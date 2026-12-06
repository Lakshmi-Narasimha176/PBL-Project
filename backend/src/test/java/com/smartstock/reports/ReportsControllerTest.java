package com.smartstock.reports;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReportsController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class ReportsControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(4L, 40L);
    private static final Instant FROM = Instant.parse("2026-12-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-12-02T00:00:00Z");

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean ReportsService service;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void reportsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/reports")
                        .queryParam("from", FROM.toString()).queryParam("to", TO.toString()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void passesAuthenticatedOwnerAndHalfOpenRangeToReportsService() throws Exception {
        when(service.get(OWNER, FROM, TO)).thenReturn(new ReportsResponse(FROM, TO,
                new ReportsResponse.Sales(new BigDecimal("12.34"), 1, List.of(), List.of(), List.of()),
                new ReportsResponse.Purchases(BigDecimal.ZERO, 0, List.of(), List.of()),
                false, "Historical sale cost unavailable"));
        mockMvc.perform(get("/api/v1/reports").header("Authorization", "Bearer " + token())
                        .queryParam("from", FROM.toString()).queryParam("to", TO.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sales.revenue").value(12.34))
                .andExpect(jsonPath("$.costOfGoodsSoldAvailable").value(false));
        verify(service).get(OWNER, FROM, TO);
    }

    private String token() {
        Instant now = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("smartstock-api").subject("4")
                        .issuedAt(now.minusSeconds(1)).expiresAt(now.plusSeconds(600))
                        .claim("email", "owner@example.com").claim("shop_id", 40).build())).getTokenValue();
    }
}
