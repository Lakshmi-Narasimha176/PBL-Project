package com.smartstock.desktop.notifications.model;

public enum NotificationSeverity {
    CRITICAL("Critical", "!", "notification-severity-critical"),
    WARNING("Warning", "▲", "notification-severity-warning"),
    INFORMATION("Information", "i", "notification-severity-information");

    private final String label;
    private final String icon;
    private final String styleClass;

    NotificationSeverity(String label, String icon, String styleClass) {
        this.label = label;
        this.icon = icon;
        this.styleClass = styleClass;
    }

    public String label() {
        return label;
    }

    public String icon() {
        return icon;
    }

    public String styleClass() {
        return styleClass;
    }
}
