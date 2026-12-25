package com.smartstock.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

@Component
public class FirebaseIdTokenVerifier {
    private final org.springframework.security.oauth2.jwt.JwtDecoder decoder;
    public FirebaseIdTokenVerifier(@Value("${firebase.project-id}") String projectId) {
        var firebaseDecoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com").build();
        firebaseDecoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("https://securetoken.google.com/" + projectId));
        this.decoder = firebaseDecoder;
    }
    public String verifyEmail(String idToken) {
        Jwt jwt = decoder.decode(idToken);
        if (!Boolean.TRUE.equals(jwt.getClaim("email_verified"))) throw new IllegalArgumentException("Google email is not verified.");
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Google account has no email.");
        return email;
    }
}
