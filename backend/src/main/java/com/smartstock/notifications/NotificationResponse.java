package com.smartstock.notifications;

import java.time.Instant;

public record NotificationResponse(Long id, String type, String title, String message, String severity,
        String relatedEntityType, Long relatedEntityId, Instant createdAt, Instant readAt, Instant resolvedAt) { }
