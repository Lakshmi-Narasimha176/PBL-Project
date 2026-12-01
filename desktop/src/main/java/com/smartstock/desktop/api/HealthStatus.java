package com.smartstock.desktop.api;

public record HealthStatus(boolean available, String message) {
    public static HealthStatus connected() {
        return new HealthStatus(true, "Backend is responding");
    }

    public static HealthStatus disconnected(String message) {
        return new HealthStatus(false, message);
    }
}
