package com.smartstock.auth;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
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

    @Autowired
    public FirebaseIdTokenVerifier(@Value("${smartstock.firebase.project-id:smart-stock-6c97f}") String projectId) {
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

    FirebaseIdTokenVerifier(JwtDecoder decoder) {
        this.decoder = decoder;
    }

    public GoogleIdentity verify(String idToken) {
        if (idToken == null || idToken.isBlank()) throw new InvalidCredentialsException();
        try {
            Jwt jwt = decoder.decode(idToken);
            String email = jwt.getClaimAsString("email");
            String subject = jwt.getSubject();
            String displayName = jwt.getClaimAsString("name");
            Boolean verified = jwt.getClaim("email_verified");
            if (email == null || email.isBlank() || subject == null || subject.isBlank()
                    || !Boolean.TRUE.equals(verified)) throw new InvalidCredentialsException();
            return new GoogleIdentity(subject, email, displayName);
        } catch (JwtException exception) {
            throw new InvalidCredentialsException();
        }
    }
}
