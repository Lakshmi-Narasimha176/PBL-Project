package com.smartstock.notifications;

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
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
import org.springframework.test.util.ReflectionTestUtils;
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
        mvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer invalid-token"))
                .andExpect(status().isUnauthorized());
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
        mvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.unreadCount").value(2));
        verify(service, org.mockito.Mockito.times(2)).summary(100L);
    }

    @Test
    void detailsReadAndResolveRoutesUseOwnerShopAndReportForeignIdsAsNotFound() throws Exception {
        Shop shop = new Shop("Test shop", "Test location");
        ReflectionTestUtils.setField(shop, "id", 100L);
        ShopNotification notification = new ShopNotification(shop, "LOW_STOCK", "Rice low", "Below threshold",
                "WARNING", "PRODUCT", 7L, null);
        ReflectionTestUtils.setField(notification, "id", 17L);
        ReflectionTestUtils.setField(notification, "createdAt", Instant.parse("2026-12-06T08:00:00Z"));
        when(service.get(100L, 17L)).thenReturn(notification);
        mvc.perform(get("/api/v1/notifications/17").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(17))
                .andExpect(jsonPath("$.relatedEntityId").value(7));

        notification.markRead(Instant.now());
        when(service.markRead(100L, 17L)).thenReturn(notification);
        mvc.perform(post("/api/v1/notifications/17/read").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.readAt").isNotEmpty());
        notification.resolve(Instant.now());
        when(service.resolve(100L, 17L)).thenReturn(notification);
        mvc.perform(post("/api/v1/notifications/17/resolve").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resolvedAt").isNotEmpty());

        when(service.get(100L, 999L)).thenThrow(new NotificationNotFoundException());
        mvc.perform(get("/api/v1/notifications/999").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
        when(service.markRead(100L, 999L)).thenThrow(new NotificationNotFoundException());
        mvc.perform(post("/api/v1/notifications/999/read").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
        when(service.resolve(100L, 999L)).thenThrow(new NotificationNotFoundException());
        mvc.perform(post("/api/v1/notifications/999/resolve").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void historyAndBulkReadDismissRoutesArePagedAndShopScoped() throws Exception {
        when(service.list(eq(100L), eq("LOW_STOCK"), isNull(), eq(true), eq(true), isNull(),
                eq(PageRequest.of(1, 5)))).thenReturn(Page.empty(PageRequest.of(1, 5)));
        mvc.perform(get("/api/v1/notifications/history").queryParam("type", "LOW_STOCK")
                        .queryParam("read", "true").queryParam("page", "1").queryParam("size", "5")
                        .header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.number").value(1)).andExpect(jsonPath("$.size").value(5));
        verify(service).list(eq(100L), eq("LOW_STOCK"), isNull(), eq(true), eq(true), isNull(),
                eq(PageRequest.of(1, 5)));

        when(service.markAllRead(100L)).thenReturn(2);
        mvc.perform(post("/api/v1/notifications/read-all").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.updatedCount").value(2));
        when(service.resolveAll(100L)).thenReturn(3);
        mvc.perform(post("/api/v1/notifications/resolve-all").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resolvedCount").value(3));
        verify(service).markAllRead(100L);
        verify(service).resolveAll(100L);
    }

    @Test
    void deleteAndClearReadRoutesAreShopScoped() throws Exception {
        mvc.perform(delete("/api/v1/notifications/17").header("Authorization", bearer()))
                .andExpect(status().isOk());
        verify(service).delete(100L, 17L);

        when(service.clearRead(100L)).thenReturn(4);
        mvc.perform(delete("/api/v1/notifications/read").header("Authorization", bearer()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.deletedCount").value(4));
        verify(service).clearRead(100L);
    }

    private String bearer() {
        Instant now = Instant.now();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder().issuer("smartstock-api").subject("10").issuedAt(now.minusSeconds(1))
                        .expiresAt(now.plusSeconds(600)).claim("shop_id", 100).build())).getTokenValue();
    }
}
