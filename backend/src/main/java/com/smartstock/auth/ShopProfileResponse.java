package com.smartstock.auth;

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
