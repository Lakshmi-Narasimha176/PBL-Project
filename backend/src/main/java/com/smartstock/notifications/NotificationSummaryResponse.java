package com.smartstock.notifications;

public record NotificationSummaryResponse(long totalNotifications, long unreadNotifications,
        long criticalAlerts, long readResolvedNotifications) { }
