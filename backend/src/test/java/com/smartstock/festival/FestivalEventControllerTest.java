package com.smartstock.festival;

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
import java.time.Instant;
import java.time.LocalDate;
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

@WebMvcTest(FestivalEventController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class FestivalEventControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean FestivalEventService service;
    @MockitoBean FestivalCalendarSyncService calendar;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) { registry.add("smartstock.jwt.secret", AuthTestSecret::value); }

    @Test
    void eventEndpointsRequireAuthenticatedOwner() throws Exception {
        mockMvc.perform(get("/api/v1/festival-events")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/festival-events").contentType(MediaType.APPLICATION_JSON)
                .content("{}" )).andExpect(status().isUnauthorized());
    }

    @Test
    void createPassesAuthenticatedShopAndExplicitEventData() throws Exception {
        var response = new FestivalEventService.FestivalEventResponse(9L, "Ugadi", "Karnataka", "Bengaluru",
                LocalDate.parse("2027-04-01"), LocalDate.parse("2027-04-02"), List.of(7L), null, false, List.of());
        when(service.create(eq(OWNER), any())).thenReturn(response);

        mockMvc.perform(post("/api/v1/festival-events")
                        .header("Authorization", "Bearer " + token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventName":"Ugadi","state":"Karnataka","city":"Bengaluru",
                                 "startDate":"2027-04-01","endDate":"2027-04-02","productIds":[7]}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.eventName").value("Ugadi"))
                .andExpect(jsonPath("$.productIds[0]").value(7));
        verify(service).create(eq(OWNER), any(FestivalEventService.FestivalEventRequest.class));
    }

    @Test
    void syncDelegatesToTransactionalOwnerMethodWithoutDetachedShopProxy() throws Exception {
        when(calendar.syncShop(eq(OWNER))).thenReturn(12);

        mockMvc.perform(post("/api/v1/festival-events/sync")
                        .header("Authorization", "Bearer " + token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.importedCount").value(12));
        verify(calendar).syncShop(eq(OWNER));
    }

    private String token() {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder().issuer("smartstock-api").subject("10")
                .issuedAt(now.minusSeconds(1)).expiresAt(now.plusSeconds(600))
                .claim("email", "owner@example.com").claim("shop_id", 100).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
