package com.smartstock.auth;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
public class FirebaseIdTokenVerifier {
    private final JwtDecoder decoder;

    public FirebaseIdTokenVerifier(@Value("${firebase.project-id}") String projectId) {
        String issuer = "https://securetoken.google.com/" + projectId;
        NimbusJwtDecoder firebaseDecoder = NimbusJwtDecoder
                .withJwkSetUri("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com")
                .build();
        OAuth2TokenValidator<Jwt> audienceValidator = jwt -> jwt.getAudience().contains(projectId)
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token", "Invalid Firebase audience.", null));
        firebaseDecoder.setJwtValidator(new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(issuer), audienceValidator));
        this.decoder = firebaseDecoder;
    }

    public FirebaseGoogleIdentity verify(String idToken) {
        if (idToken == null || idToken.isBlank()) throw new InvalidCredentialsException();
        try {
            Jwt jwt = decoder.decode(idToken);
            String email = jwt.getClaimAsString("email");
            Boolean verified = jwt.getClaim("email_verified");
            if (email == null || !Boolean.TRUE.equals(verified)) throw new InvalidCredentialsException();
            return new FirebaseGoogleIdentity(email, jwt.getClaimAsString("name"));
        } catch (JwtException exception) {
            throw new InvalidCredentialsException();
        }
    }
}
