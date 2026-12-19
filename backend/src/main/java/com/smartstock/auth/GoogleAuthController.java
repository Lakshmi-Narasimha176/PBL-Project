package com.smartstock.auth;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class GoogleAuthController {
    private final JwtDecoder firebaseJwtDecoder;
    private final ShopOwnerAuthService authService;

    public GoogleAuthController(
            @Qualifier("firebaseJwtDecoder") JwtDecoder firebaseJwtDecoder,
            ShopOwnerAuthService authService) {
        this.firebaseJwtDecoder = firebaseJwtDecoder;
        this.authService = authService;
    }

    @PostMapping("/google")
    @ResponseStatus(HttpStatus.OK)
    public AuthResponse signInWithGoogle(@Valid @RequestBody GoogleAuthRequest request) {
        Jwt firebaseUser = firebaseJwtDecoder.decode(request.idToken());
        String email = firebaseUser.getClaimAsString("email");
        String ownerName = firebaseUser.getClaimAsString("name");
        Boolean emailVerified = firebaseUser.getClaim("email_verified");

        if (!Boolean.TRUE.equals(emailVerified) || email == null || email.isBlank()) {
            throw new InvalidCredentialsException();
        }
        if (ownerName == null || ownerName.isBlank()) {
            ownerName = email.substring(0, email.indexOf('@'));
        }
        return authService.loginWithGoogle(email, ownerName, request.shopName(), request.shopLocation());
    }
}
