package com.smartstock.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import java.util.Map;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class FirebaseIdTokenVerifierTest {
    @Test
    void returnsOnlyServerDecodedVerifiedIdentityClaims() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        when(decoder.decode("id-token")).thenReturn(Jwt.withTokenValue("id-token")
                .headers(headers -> headers.putAll(Map.of("alg", "RS256")))
                .subject("firebase-subject")
                .claim("email", "Owner@Example.com")
                .claim("email_verified", true)
                .claim("name", "Owner")
                .build());

        GoogleIdentity identity = new FirebaseIdTokenVerifier(decoder).verify("id-token");

        assertEquals("firebase-subject", identity.subject());
        assertEquals("Owner@Example.com", identity.email());
        assertEquals("Owner", identity.displayName());
    }

    @Test
    void rejectsUnverifiedEmail() {
        JwtDecoder decoder = mock(JwtDecoder.class);
        when(decoder.decode("id-token")).thenReturn(Jwt.withTokenValue("id-token")
                .headers(headers -> headers.putAll(Map.of("alg", "RS256")))
                .subject("firebase-subject")
                .claim("email", "owner@example.com")
                .claim("email_verified", false)
                .build());

        assertThrows(InvalidCredentialsException.class,
                () -> new FirebaseIdTokenVerifier(decoder).verify("id-token"));
    }
}
