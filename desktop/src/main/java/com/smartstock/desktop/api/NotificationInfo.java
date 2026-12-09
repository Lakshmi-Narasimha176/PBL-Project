package com.smartstock.desktop.api;

import java.time.Instant;

public record NotificationInfo(Long id, String type, String title, String message, String severity,
        String relatedEntityType, Long relatedEntityId, Instant createdAt, Instant readAt, Instant resolvedAt) { }
