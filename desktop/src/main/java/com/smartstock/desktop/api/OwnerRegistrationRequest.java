package com.smartstock.desktop.api;

public record OwnerRegistrationRequest(
        String shopName,
        String shopLocation,
        String ownerName,
        String email,
        String password,
        String passwordConfirmation) {
    @Override
    public String toString() {
        return "OwnerRegistrationRequest[shopName=" + shopName + ", shopLocation=" + shopLocation
                + ", ownerName=" + ownerName + ", email=" + email
                + ", password=[REDACTED], passwordConfirmation=[REDACTED]]";
    }
}
