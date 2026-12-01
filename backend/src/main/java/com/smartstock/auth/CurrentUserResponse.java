package com.smartstock.auth;

public record CurrentUserResponse(
        Long ownerId,
        String ownerName,
        String ownerEmail,
        Long shopId,
        String shopName,
        String shopLocation) {
}
