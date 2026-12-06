package com.smartstock.notifications;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.ShopNotification;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service) { this.service = service; }

    @GetMapping
    public Page<NotificationResponse> list(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String severity,
            @RequestParam(required = false) Boolean read,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return service.list(owner.shopId(), type, severity, read, search, PageRequest.of(page, size))
                .map(NotificationController::response);
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("unreadCount", service.unreadCount(owner.shopId()));
    }

    @GetMapping("/{notificationId}")
    public NotificationResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        return response(service.get(owner.shopId(), notificationId));
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        return response(service.markRead(owner.shopId(), notificationId));
    }

    @PatchMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("updatedCount", service.markAllRead(owner.shopId()));
    }

    @DeleteMapping("/{notificationId}")
    public void delete(@AuthenticationPrincipal ShopOwnerPrincipal owner, @PathVariable Long notificationId) {
        service.delete(owner.shopId(), notificationId);
    }

    @DeleteMapping("/read")
    public Map<String, Integer> clearRead(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("deletedCount", service.clearRead(owner.shopId()));
    }

    private static NotificationResponse response(ShopNotification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getMessage(), notification.getSeverity(), notification.getRelatedEntityType(),
                notification.getRelatedEntityId(), notification.getCreatedAt(), notification.getReadAt(),
                notification.getResolvedAt());
    }

    public record NotificationResponse(Long id, String type, String title, String message, String severity,
            String relatedEntityType, Long relatedEntityId, java.time.Instant createdAt,
            java.time.Instant readAt, java.time.Instant resolvedAt) {}
}
