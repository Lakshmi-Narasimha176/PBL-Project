package com.smartstock.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterOwnerRequest(
        @NotBlank @Size(max = 150) String shopName,
        @NotBlank @Size(max = 255) String shopLocation,
        @NotBlank @Size(max = 150) String ownerName,
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Pattern(
                regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{12,72}$",
                message = "Password must be 12 to 72 characters and include lowercase, uppercase, number, and symbol.")
        String password,
        @NotBlank @Size(max = 72) String passwordConfirmation) {
    @Override
    public String toString() {
        return "RegisterOwnerRequest[shopName=" + shopName + ", shopLocation=" + shopLocation
                + ", ownerName=" + ownerName + ", email=" + email
                + ", password=[REDACTED], passwordConfirmation=[REDACTED]]";
    }
}
