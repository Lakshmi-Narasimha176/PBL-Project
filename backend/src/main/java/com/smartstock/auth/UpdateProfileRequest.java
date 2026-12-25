package com.smartstock.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(
        @NotBlank @Size(max = 150) String shopName,
        @NotBlank @Size(max = 150) String ownerName,
        @Size(max = 255) String shopLocation,
        @Size(max = 20) String phoneNumber,
        @Email @Size(max = 254) String emailAddress,
        @Size(max = 100) String shopCategory,
        @Size(max = 500) String fullAddress,
        @Size(max = 100) String city,
        @Size(max = 100) String state,
        @Size(max = 10) String pinCode) {
}
