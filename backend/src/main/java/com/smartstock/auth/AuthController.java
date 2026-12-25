package com.smartstock.auth;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final ShopOwnerAuthService authService;

    public AuthController(ShopOwnerAuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterOwnerRequest request) {
        return authService.register(request);
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/google")
    public AuthResponse googleLogin(@Valid @RequestBody GoogleLoginRequest request, FirebaseIdTokenVerifier verifier) {
        return authService.loginWithGoogle(verifier.verify(request.idToken()));
    }

    @GetMapping("/me")
    public CurrentUserResponse currentUser(@AuthenticationPrincipal ShopOwnerPrincipal principal) {
        return authService.currentUser(principal);
    }

    @GetMapping("/profile")
    public ShopProfileResponse getProfile(@AuthenticationPrincipal ShopOwnerPrincipal principal) {
        return authService.getProfile(principal);
    }

    @PutMapping("/profile")
    public ShopProfileResponse updateProfile(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @Valid @RequestBody UpdateProfileRequest request) {
        return authService.updateProfile(principal, request);
    }
}
