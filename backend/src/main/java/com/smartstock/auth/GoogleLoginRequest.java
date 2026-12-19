package com.smartstock.auth;

import jakarta.validation.constraints.NotBlank;

public record GoogleLoginRequest(@NotBlank String idToken) {
    @Override
    public String toString() {
        return "GoogleLoginRequest[idToken=[REDACTED]]";
    }
}
