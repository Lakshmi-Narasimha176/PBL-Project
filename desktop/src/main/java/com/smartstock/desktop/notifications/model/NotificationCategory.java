package com.smartstock.desktop.notifications.model;

public enum NotificationCategory {
    LOW_STOCK("Low-stock alert", "↓"),
    OUT_OF_STOCK("Out-of-stock alert", "×"),
    EXPIRY_WARNING("Expiry warning", "◷"),
    PURCHASE_REMINDER("Purchase reminder", "↻"),
    SUPPLIER_ALERT("Supplier alert", "S"),
    SALES_INVENTORY("Sales & inventory", "⇅"),
    AI_RECOMMENDATION("AI recommendation", "✦"),
    FESTIVAL_EVENT("Festival event", "✷");

    private final String label;
    private final String icon;

    NotificationCategory(String label, String icon) {
        this.label = label;
        this.icon = icon;
    }

    public String label() {
        return label;
    }

    public String icon() {
        return icon;
    }
}
