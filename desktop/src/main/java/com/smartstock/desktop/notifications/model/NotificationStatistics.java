package com.smartstock.desktop.notifications.model;

public record NotificationStatistics(
        int totalNotifications,
        int unreadNotifications,
        int criticalAlerts,
        int readResolvedNotifications) {
}
