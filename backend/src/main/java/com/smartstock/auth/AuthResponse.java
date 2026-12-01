package com.smartstock.auth;

import java.time.Instant;

public record AuthResponse(
        String accessToken,
        String tokenType,
        Instant expiresAt,
        Long ownerId,
        String ownerName,
        String ownerEmail,
        Long shopId,
        String shopName,
        String shopLocation) {
    @Override
    public String toString() {
        return "AuthResponse[accessToken=[REDACTED], tokenType=" + tokenType + ", expiresAt=" + expiresAt
                + ", ownerId=" + ownerId + ", ownerName=" + ownerName + ", ownerEmail=" + ownerEmail
                + ", shopId=" + shopId + ", shopName=" + shopName + ", shopLocation=" + shopLocation + "]";
    }
}
