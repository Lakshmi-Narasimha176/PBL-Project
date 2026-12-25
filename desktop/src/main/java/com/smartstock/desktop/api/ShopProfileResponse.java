package com.smartstock.desktop.api;

/**
 * Full shop profile response from the backend, including extended fields
 * added in V8 migration (phone, email, category, address, city, state, pin).
 */
public record ShopProfileResponse(
        Long ownerId,
        String ownerName,
        String ownerEmail,
        Long shopId,
        String shopName,
        String shopLocation,
        String phoneNumber,
        String emailAddress,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode) {
}
