package com.smartstock.settings;

import com.smartstock.auth.ShopOwnerPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shop-profile")
public class ShopProfileController {
    private final ShopProfileService service;

    public ShopProfileController(ShopProfileService service) {
        this.service = service;
    }

    @GetMapping
    public ShopProfileResponse current(@AuthenticationPrincipal ShopOwnerPrincipal principal) {
        return service.current(principal);
    }

    @PutMapping
    public ShopProfileResponse update(
            @AuthenticationPrincipal ShopOwnerPrincipal principal,
            @Valid @RequestBody UpdateShopProfileRequest request) {
        return service.update(principal, request);
    }

    @org.springframework.web.bind.annotation.PostMapping("/detect-location")
    public ShopProfileResponse detectLocation(@AuthenticationPrincipal ShopOwnerPrincipal principal) {
        return service.detectLocation(principal);
    }
}
