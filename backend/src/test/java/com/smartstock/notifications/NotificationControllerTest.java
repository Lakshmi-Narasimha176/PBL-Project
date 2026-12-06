package com.smartstock.notifications;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(NotificationController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class NotificationControllerTest {
    private static final ShopOwnerPrincipal OWNER = new ShopOwnerPrincipal(10L, 100L);
    @Autowired MockMvc mvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean NotificationService service;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void requiresAuthenticationAndUsesShopFromAuthenticatedPrincipal() throws Exception {
        mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
        when(service.list(eq(100L), eq("LOW_STOCK"), isNull(), eq(false), isNull(), eq("rice"),
                eq(PageRequest.of(1, 10)))).thenReturn(Page.empty());

        mvc.perform(get("/api/v1/notifications").queryParam("shopId", "200")
                        .queryParam("type", "LOW_STOCK").queryParam("read", "false")
                        .queryParam("search", "rice").queryParam("page", "1").queryParam("size", "10")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());

        verify(service).list(eq(100L), eq("LOW_STOCK"), isNull(), eq(false), isNull(), eq("rice"),
                eq(PageRequest.of(1, 10)));
    }

    @Test
    void validatesPaginationAndTypeFilters() throws Exception {
        mvc.perform(get("/api/v1/notifications").queryParam("page", "-1").header("Authorization", bearer()))
                .andExpect(status().isBadRequest());
        when(service.list(eq(100L), eq("OTHER"), isNull(), isNull(), isNull(), isNull(), eq(PageRequest.of(0, 20))))
                .thenThrow(new InvalidNotificationRequestException("Unknown notification type."));
        mvc.perform(get("/api/v1/notifications").queryParam("type", "OTHER")
                        .header("Authorization", bearer()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void salesHistoryStyleSummaryIsShopScoped() throws Exception {
        when(service.summary(100L)).thenReturn(new NotificationSummaryResponse(8, 2, 1, 6));
        mvc.perform(get("/api/v1/notifications/summary").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalNotifications").value(8))
                .andExpect(jsonPath("$.unreadNotifications").value(2));
        verify(service).summary(100L);
    }

    private String bearer() {
        Instant now = Instant.now();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("smartstock-api").subject("10").issuedAt(now.minusSeconds(1))
                        .expiresAt(now.plusSeconds(600)).claim("shop_id", 100).build())).getTokenValue();
    }
}
