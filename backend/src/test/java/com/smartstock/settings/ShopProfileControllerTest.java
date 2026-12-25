package com.smartstock.settings;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.config.JwtConfiguration;
import com.smartstock.config.SecurityConfig;
import java.time.Instant;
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

@WebMvcTest(ShopProfileController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class ShopProfileControllerTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private JwtEncoder jwtEncoder;
    @MockitoBean private ShopProfileService service;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void readsOnlyTheAuthenticatedOwnersShopProfile() throws Exception {
        when(service.current(new ShopOwnerPrincipal(10L, 100L))).thenReturn(profile("Shop A"));

        mockMvc.perform(get("/api/v1/shop-profile?shopId=200")
                        .header("Authorization", "Bearer " + token(10, 100)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopName").value("Shop A"))
                .andExpect(jsonPath("$.shopId").value(100))
                .andExpect(jsonPath("$.emailAddress").value("owner@example.com"));

        verify(service).current(new ShopOwnerPrincipal(10L, 100L));
    }

    @Test
    void updatesAProfileForTheAuthenticatedOwner() throws Exception {
        when(service.update(any(), any())).thenReturn(profile("Updated Shop"));

        mockMvc.perform(put("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(10, 100))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.shopName").value("Updated Shop"));

        verify(service).update(
                new ShopOwnerPrincipal(10L, 100L),
                new UpdateShopProfileRequest("Updated Shop", "Owner Name", "9876543210",
                        "owner@example.com", "Grocery", "Main Road", "Pune", "Maharashtra", "411001"));
    }

    @Test
    void rejectsInvalidProfileValuesBeforeCallingTheService() throws Exception {
        mockMvc.perform(put("/api/v1/shop-profile")
                        .header("Authorization", "Bearer " + token(10, 100))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopName":"","ownerName":"Owner","phoneNumber":"123",
                                 "emailAddress":"invalid","shopCategory":"","fullAddress":"Address",
                                 "city":"Pune","state":"Maharashtra","pinCode":"12345"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors.phoneNumber").exists())
                .andExpect(jsonPath("$.fieldErrors.pinCode").exists());

        verify(service, never()).update(any(), any());
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/shop-profile"))
                .andExpect(status().isUnauthorized());
    }

    private String token(long ownerId, long shopId) {
        Instant now = Instant.now();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                JwtClaimsSet.builder()
                        .issuer(JwtTokenService.ISSUER)
                        .subject(Long.toString(ownerId))
                        .issuedAt(now)
                        .expiresAt(now.plusSeconds(600))
                        .claim("email", "owner@example.com")
                        .claim("shop_id", shopId)
                        .build())).getTokenValue();
    }

    private static ShopProfileResponse profile(String shopName) {
        return new ShopProfileResponse(10L, "Owner Name", "owner@example.com", 100L,
                shopName, "9876543210", "Grocery", "Main Road", "Pune", "Maharashtra", "411001");
    }

    private static String validRequest() {
        return """
                {"shopName":"Updated Shop","ownerName":"Owner Name","phoneNumber":"9876543210",
                 "emailAddress":"owner@example.com","shopCategory":"Grocery","fullAddress":"Main Road",
                 "city":"Pune","state":"Maharashtra","pinCode":"411001",
                 "marketArea":"","timezone":"Asia/Kolkata"}
                """;
    }
}
