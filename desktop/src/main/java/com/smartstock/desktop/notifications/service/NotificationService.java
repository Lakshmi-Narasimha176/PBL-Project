package com.smartstock.desktop.notifications.service;

import com.smartstock.desktop.notifications.data.MockNotificationRepository;
import com.smartstock.desktop.notifications.model.Notification;
import com.smartstock.desktop.notifications.model.NotificationCategory;
import com.smartstock.desktop.notifications.model.NotificationReadFilter;
import com.smartstock.desktop.notifications.model.NotificationSeverity;
import com.smartstock.desktop.notifications.model.NotificationStatistics;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class NotificationService {
    private final MockNotificationRepository repository;

    public NotificationService() {
        this(new MockNotificationRepository());
    }

    public NotificationService(MockNotificationRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public List<Notification> notifications() {
        return repository.notifications();
    }

    public List<Notification> filter(
            String searchQuery,
            NotificationCategory category,
            NotificationSeverity severity,
            NotificationReadFilter readFilter) {
        String query = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        NotificationReadFilter status = Objects.requireNonNull(readFilter, "readFilter");
        return repository.notifications().stream()
                .filter(notification -> query.isEmpty()
                        || notification.title().toLowerCase(Locale.ROOT).contains(query)
                        || notification.description().toLowerCase(Locale.ROOT).contains(query))
                .filter(notification -> category == null || notification.category() == category)
                .filter(notification -> severity == null || notification.severity() == severity)
                .filter(notification -> status == NotificationReadFilter.ALL
                        || (status == NotificationReadFilter.READ) == notification.isRead())
                .sorted(Comparator.comparing(Notification::timestamp).reversed()
                        .thenComparing(Notification::id))
                .toList();
    }

    public boolean markAsRead(String id) {
        Notification notification = findById(id);
        if (notification == null || notification.isRead()) {
            return false;
        }
        notification.markAsRead();
        return true;
    }

    public int markAllAsRead() {
        int changed = 0;
        for (Notification notification : repository.notifications()) {
            if (!notification.isRead()) {
                notification.markAsRead();
                changed++;
            }
        }
        return changed;
    }

    public void clearAll() {
        repository.clear();
    }

    public NotificationStatistics statistics() {
        List<Notification> notifications = repository.notifications();
        int unread = (int) notifications.stream().filter(notification -> !notification.isRead()).count();
        int critical = (int) notifications.stream()
                .filter(notification -> notification.severity() == NotificationSeverity.CRITICAL).count();
        return new NotificationStatistics(notifications.size(), unread, critical, notifications.size() - unread);
    }

    private Notification findById(String id) {
        return repository.findById(Objects.requireNonNull(id, "id")).orElse(null);
    }
}
