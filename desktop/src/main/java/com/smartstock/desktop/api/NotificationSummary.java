package com.smartstock.desktop.api;

public record NotificationSummary(long totalNotifications, long unreadNotifications,
        long criticalAlerts, long readResolvedNotifications) { }
