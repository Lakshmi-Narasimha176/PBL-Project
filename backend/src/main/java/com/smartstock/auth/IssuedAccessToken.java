package com.smartstock.auth;

import java.time.Instant;

public record IssuedAccessToken(String value, Instant expiresAt) {
    @Override
    public String toString() {
        return "IssuedAccessToken[value=[REDACTED], expiresAt=" + expiresAt + "]";
    }
}
