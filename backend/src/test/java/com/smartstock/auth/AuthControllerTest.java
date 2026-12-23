package com.smartstock.auth;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, JwtConfiguration.class})
class AuthControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private ShopOwnerAuthService authService;

    @MockitoBean
    private FirebaseIdTokenVerifier firebaseIdTokenVerifier;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void registrationReturnsTokenAndNeverReturnsPasswordHash() throws Exception {
        when(authService.register(any())).thenReturn(authResponse());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRegistrationJson()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").value("test-token"))
                .andExpect(jsonPath("$.shopName").value("Corner Shop"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registrationRejectsInvalidFieldsWithoutCallingService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shopName":"","shopLocation":"Main Street","ownerName":"Owner",
                                 "email":"invalid","password":"weak","passwordConfirmation":"weak"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors").exists());
    }

    @Test
    void duplicateEmailReturnsConflict() throws Exception {
        when(authService.register(any())).thenThrow(new DuplicateOwnerEmailException());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRegistrationJson()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_EMAIL"));
    }

    @Test
    void invalidCredentialsReturnGenericUnauthorizedResponse() throws Exception {
        when(authService.login(any())).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"owner@example.com","password":"wrong-password"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Email or password is incorrect."));
    }

    @Test
    void googleLoginVerifiesIdTokenBeforeIssuingSmartStockSession() throws Exception {
        when(firebaseIdTokenVerifier.verify("firebase-id-token"))
                .thenReturn(new GoogleIdentity("google-subject", "owner@example.com", "Owner"));
        when(authService.loginWithGoogle(new GoogleIdentity("google-subject", "owner@example.com", "Owner")))
                .thenReturn(authResponse());

        mockMvc.perform(post("/api/v1/auth/google")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"firebase-id-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("test-token"));

        verify(firebaseIdTokenVerifier).verify("firebase-id-token");
        verify(authService).loginWithGoogle(new GoogleIdentity("google-subject", "owner@example.com", "Owner"));
    }

    @Test
    void expiredAndInvalidBearerTokensAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer " + token(10, 100, Instant.now().minusSeconds(120))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/auth/me")
                        .header("Authorization", "Bearer not-a-signed-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void currentUserUsesShopFromAuthenticatedPrincipalNotRequestParameters() throws Exception {
        when(authService.currentUser(any())).thenReturn(new CurrentUserResponse(
                10L, "Owner A", "a@example.com", 100L, "Shop A", "Location A"));

        mockMvc.perform(get("/api/v1/auth/me?shopId=200")
                        .header("Authorization", "Bearer " + token(10, 100, Instant.now().plusSeconds(600))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Owner A"))
                .andExpect(jsonPath("$.shopId").value(100))
                .andExpect(jsonPath("$.shopName").value("Shop A"));

        verify(authService).currentUser(new ShopOwnerPrincipal(10L, 100L));
    }

    private String token(long ownerId, long shopId, Instant expiresAt) {
        Instant now = Instant.now();
        Instant issuedAt = expiresAt.isBefore(now) ? expiresAt.minusSeconds(60) : now.minusSeconds(10);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(JwtTokenService.ISSUER)
                .subject(Long.toString(ownerId))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", "owner@example.com")
                .claim("shop_id", shopId)
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
    }

    private static AuthResponse authResponse() {
        return new AuthResponse(
                "test-token",
                "Bearer",
                Instant.parse("2026-01-01T00:15:00Z"),
                10L,
                "Owner Name",
                "owner@example.com",
                100L,
                "Corner Shop",
                "Main Street");
    }

    private static String validRegistrationJson() {
        return """
                {"shopName":"Corner Shop","shopLocation":"Main Street","ownerName":"Owner Name",
                 "email":"owner@example.com","password":"StrongPassword1!",
                 "passwordConfirmation":"StrongPassword1!"}
                """;
    }
}
