package com.smartstock.desktop.notifications.model;

public enum NotificationReadFilter {
    ALL("All statuses"),
    UNREAD("Unread"),
    READ("Read / resolved");

    private final String label;

    NotificationReadFilter(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
