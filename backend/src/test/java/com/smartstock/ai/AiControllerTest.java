package com.smartstock.ai;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collections;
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

@WebMvcTest(AiController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class AiControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private AiIntegrationService aiIntegrationService;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
        registry.add("smartstock.cors.allowed-origins",
                () -> "http://127.0.0.1:5173,http://localhost:5173");
    }

    @Test
    void unauthenticatedAiRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/ai/inventory-insights"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/demand-forecast")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":1,"horizonDays":30}
                                """))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v1/ai/procurement-recommendations"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredProcurementTokenIsRejectedAsUnauthorized() throws Exception {
        Instant now = Instant.now();
        String expired = token(now.minusSeconds(900), now.minusSeconds(600));
        mockMvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + expired)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void corsRejectsUnapprovedOriginWithForbidden() throws Exception {
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options(
                        "/api/v1/ai/procurement-recommendations")
                        .header("Origin", "https://unapproved.example")
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isForbidden());
    }

    @Test
    void statusEndpointReturnsOk() throws Exception {
        when(aiIntegrationService.status())
                .thenReturn(new AiDtos.StatusResponse("ok", List.of("inventory-insights", "demand-forecast")));

        mockMvc.perform(get("/api/v1/ai/status")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok"))
                .andExpect(jsonPath("$.supported_capabilities[0]").value("inventory-insights"));
    }

    @Test
    void inventoryInsightsUsesAuthenticatedPrincipal() throws Exception {
        when(aiIntegrationService.inventoryInsights(eq(OWNER)))
                .thenReturn(new AiDtos.InventoryInsightsResponse(
                        "2026-11-25T12:00:00Z", 2, 1, 0,
                        List.of(new AiDtos.InventoryRisk(
                                1L, "Rice", "RICE-1", "kg",
                                new BigDecimal("3.00"), new BigDecimal("5.00"),
                                "approaching_threshold", null, null,
                                "Low stock", "high", "sufficient"))));

        mockMvc.perform(get("/api/v1/ai/inventory-insights")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product_count").value(2))
                .andExpect(jsonPath("$.low_stock_count").value(1))
                .andExpect(jsonPath("$.risks[0].product_name").value("Rice"));

        verify(aiIntegrationService).inventoryInsights(OWNER);
    }

    @Test
    void demandForecastRejectsInvalidInputs() throws Exception {
        // Missing productId
        mockMvc.perform(post("/api/v1/ai/demand-forecast")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"horizonDays":30}
                                """))
                .andExpect(status().isBadRequest());

        // Negative/zero horizonDays
        mockMvc.perform(post("/api/v1/ai/demand-forecast")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":1,"horizonDays":0}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void demandForecastSuccessWithAuthenticatedOwner() throws Exception {
        when(aiIntegrationService.demandForecast(eq(OWNER), any()))
                .thenReturn(new AiDtos.DemandForecastResponse(
                        1L, 30, List.of(new BigDecimal("2.5")), new BigDecimal("75.0"),
                        "low", "high", "sufficient", "linear_regression", Collections.emptyMap(),
                        "unvalidated_predictive_accuracy", "Clear trend"));

        mockMvc.perform(post("/api/v1/ai/demand-forecast")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"productId":1,"horizonDays":30}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.product_id").value(1))
                .andExpect(jsonPath("$.model_or_rule").value("linear_regression"));

        verify(aiIntegrationService).demandForecast(eq(OWNER), any());
    }

    @Test
    void procurementRecommendationsRejectsNegativeBudget() throws Exception {
        mockMvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + token())
                        .header("Origin", "http://127.0.0.1:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"availableBudget": -100}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void procurementRecommendationsAcceptsAuthenticatedShopOwner() throws Exception {
        when(aiIntegrationService.procurementRecommendations(eq(OWNER), any()))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-12-19T12:00:00Z", List.of()));

        mockMvc.perform(post("/api/v1/ai/procurement-recommendations")
                        .header("Authorization", "Bearer " + token())
                        .header("Origin", "http://127.0.0.1:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leadTimeDays\":7,\"horizonDays\":30,\"availableBudget\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations").isArray())
                .andExpect(jsonPath("$.recommendations").isEmpty());

        verify(aiIntegrationService).procurementRecommendations(eq(OWNER), any());
    }

    @Test
    void aiServiceUnavailableReturns503WithDiagnosticGuidance() throws Exception {
        when(aiIntegrationService.inventoryInsights(eq(OWNER)))
                .thenThrow(new AiIntegrationException("The AI service rejected authentication."));

        mockMvc.perform(get("/api/v1/ai/inventory-insights")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"))
                .andExpect(jsonPath("$.title").value("AI service unavailable"));
    }

    private String token() {
        Instant now = Instant.now();
        return token(now.minusSeconds(1), now.plusSeconds(600));
    }

    private String token(Instant issuedAt, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("smartstock-api")
                .subject("10")
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", "owner@example.com")
                .claim("shop_id", 100)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
    }
}
