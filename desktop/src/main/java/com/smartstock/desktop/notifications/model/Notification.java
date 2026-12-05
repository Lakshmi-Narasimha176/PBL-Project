package com.smartstock.desktop.notifications.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

public final class Notification {
    private final String id;
    private final String title;
    private final String description;
    private final NotificationCategory category;
    private final LocalDateTime timestamp;
    private final NotificationSeverity severity;
    private final String relatedEntity;
    private final Integer stockQuantity;
    private final LocalDate expiryDate;
    private final String suggestedAction;
    private boolean read;

    public Notification(
            String id,
            String title,
            String description,
            NotificationCategory category,
            LocalDateTime timestamp,
            NotificationSeverity severity,
            String relatedEntity,
            Integer stockQuantity,
            LocalDate expiryDate,
            String suggestedAction,
            boolean read) {
        this.id = requireText(id, "id");
        this.title = requireText(title, "title");
        this.description = requireText(description, "description");
        this.category = Objects.requireNonNull(category, "category");
        this.timestamp = Objects.requireNonNull(timestamp, "timestamp");
        this.severity = Objects.requireNonNull(severity, "severity");
        this.relatedEntity = requireText(relatedEntity, "relatedEntity");
        if (stockQuantity != null && stockQuantity < 0) {
            throw new IllegalArgumentException("Stock quantity cannot be negative");
        }
        this.stockQuantity = stockQuantity;
        this.expiryDate = expiryDate;
        this.suggestedAction = requireText(suggestedAction, "suggestedAction");
        this.read = read;
    }

    public String id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String description() {
        return description;
    }

    public NotificationCategory category() {
        return category;
    }

    public LocalDateTime timestamp() {
        return timestamp;
    }

    public NotificationSeverity severity() {
        return severity;
    }

    public String relatedEntity() {
        return relatedEntity;
    }

    public Integer stockQuantity() {
        return stockQuantity;
    }

    public LocalDate expiryDate() {
        return expiryDate;
    }

    public String suggestedAction() {
        return suggestedAction;
    }

    public boolean isRead() {
        return read;
    }

    public void markAsRead() {
        read = true;
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " cannot be blank");
        }
        return value;
    }
}
