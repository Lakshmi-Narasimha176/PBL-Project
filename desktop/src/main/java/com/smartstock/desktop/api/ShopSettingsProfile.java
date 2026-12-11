package com.smartstock.desktop.api;

public record ShopSettingsProfile(
        Long ownerId,
        String ownerName,
        String emailAddress,
        Long shopId,
        String shopName,
        String phoneNumber,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode) {
}
