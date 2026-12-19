package com.smartstock.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GoogleAuthRequest(
        @NotBlank @Size(max = 8192) String idToken,
        @Size(max = 150) String shopName,
        @Size(max = 255) String shopLocation) {
}
