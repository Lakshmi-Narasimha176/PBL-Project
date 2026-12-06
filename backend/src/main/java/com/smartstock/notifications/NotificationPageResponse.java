package com.smartstock.notifications;

import java.util.List;
import org.springframework.data.domain.Page;

/** Stable paginated Notifications API response independent of Spring Data's PageImpl JSON format. */
public record NotificationPageResponse(List<NotificationResponse> content, long totalElements,
        int totalPages, int number, int size) {
    public NotificationPageResponse {
        content = List.copyOf(content);
    }

    static NotificationPageResponse from(Page<NotificationResponse> page) {
        return new NotificationPageResponse(page.getContent(), page.getTotalElements(), page.getTotalPages(),
                page.getNumber(), page.getSize());
    }
}
