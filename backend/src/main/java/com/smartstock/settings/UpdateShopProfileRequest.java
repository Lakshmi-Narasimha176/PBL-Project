package com.smartstock.settings;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateShopProfileRequest(
        @NotBlank @Size(max = 150) String shopName,
        @NotBlank @Size(max = 150) String ownerName,
        @NotBlank @Pattern(regexp = "^(?:\\+91[- ]?)?[6-9]\\d{9}$")
        @Size(max = 16) String phoneNumber,
        @NotBlank @Email @Size(max = 254) String emailAddress,
        @Size(max = 150) String shopCategory,
        @NotBlank @Size(max = 255) String fullAddress,
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 100) String state,
        @NotBlank @Pattern(regexp = "^[1-9]\\d{5}$") String pinCode,
        @Size(max = 120) String marketArea,
        @Size(max = 64) String timezone) {
    public UpdateShopProfileRequest(String shopName, String ownerName, String phoneNumber, String emailAddress,
            String shopCategory, String fullAddress, String city, String state, String pinCode) {
        this(shopName, ownerName, phoneNumber, emailAddress, shopCategory, fullAddress, city, state, pinCode, "", "Asia/Kolkata");
    }
}
