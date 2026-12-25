package com.smartstock.desktop.api;

/**
 * Request DTO for updating the authenticated shop's profile.
 */
public record UpdateProfileRequest(
        String shopName,
        String ownerName,
        String shopLocation,
        String phoneNumber,
        String emailAddress,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode) {
}
