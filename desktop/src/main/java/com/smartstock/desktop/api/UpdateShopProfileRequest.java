package com.smartstock.desktop.api;

public record UpdateShopProfileRequest(
        String shopName,
        String ownerName,
        String phoneNumber,
        String emailAddress,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode) {
}
