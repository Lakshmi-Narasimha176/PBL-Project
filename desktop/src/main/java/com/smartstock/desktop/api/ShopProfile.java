package com.smartstock.desktop.api;

public record ShopProfile(
        Long ownerId,
        String ownerName,
        String ownerEmail,
        Long shopId,
        String shopName,
        String shopLocation) {
}
