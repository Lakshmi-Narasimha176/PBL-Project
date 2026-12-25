package com.smartstock.notifications;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.ShopNotification;
import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) { this.service = service; }

    @GetMapping
    public NotificationPageResponse list(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String type, @RequestParam(required = false) Boolean read,
            @RequestParam(required = false) String severity, @RequestParam(required = false) Boolean resolved,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        validatePage(page, size);
        return NotificationPageResponse.from(service
                .list(owner.shopId(), type, severity, read, resolved, search, PageRequest.of(page, size))
                .map(NotificationController::response));
    }

    @GetMapping("/history")
    public NotificationPageResponse history(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @RequestParam(required = false) String type, @RequestParam(required = false) Boolean read,
            @RequestParam(required = false) String severity, @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        validatePage(page, size);
        return NotificationPageResponse.from(service
                .list(owner.shopId(), type, severity, read, true, search, PageRequest.of(page, size))
                .map(NotificationController::response));
    }

    @GetMapping("/summary")
    public NotificationSummaryResponse summary(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return service.summary(owner.shopId());
    }

    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("unreadCount", service.summary(owner.shopId()).unreadNotifications());
    }

    @GetMapping("/{notificationId}")
    public NotificationResponse get(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        return response(service.get(owner.shopId(), notificationId));
    }

    @PostMapping("/{notificationId}/read")
    public NotificationResponse markRead(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        return response(service.markRead(owner.shopId(), notificationId));
    }

    @PostMapping("/read-all")
    public Map<String, Integer> markAllRead(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("updatedCount", service.markAllRead(owner.shopId()));
    }

    @PostMapping("/{notificationId}/resolve")
    public NotificationResponse resolve(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        return response(service.resolve(owner.shopId(), notificationId));
    }

    @PostMapping("/resolve-all")
    public Map<String, Integer> resolveAll(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("resolvedCount", service.resolveAll(owner.shopId()));
    }

    @DeleteMapping("/{notificationId}")
    public void delete(@AuthenticationPrincipal ShopOwnerPrincipal owner,
            @PathVariable Long notificationId) {
        service.delete(owner.shopId(), notificationId);
    }

    @DeleteMapping("/read")
    public Map<String, Integer> clearRead(@AuthenticationPrincipal ShopOwnerPrincipal owner) {
        return Map.of("deletedCount", service.clearRead(owner.shopId()));
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new InvalidNotificationRequestException("Provide valid notification pagination values.");
        }
    }

    private static NotificationResponse response(ShopNotification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(), n.getSeverity(),
                n.getRelatedEntityType(), n.getRelatedEntityId(), n.getCreatedAt(), n.getReadAt(), n.getResolvedAt());
    }
}
