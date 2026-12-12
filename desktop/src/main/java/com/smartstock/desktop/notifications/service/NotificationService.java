package com.smartstock.desktop.notifications.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.NotificationInfo;
import com.smartstock.desktop.api.NotificationPage;
import com.smartstock.desktop.api.NotificationSummary;
import com.smartstock.desktop.notifications.data.MockNotificationRepository;
import com.smartstock.desktop.notifications.model.Notification;
import com.smartstock.desktop.notifications.model.NotificationCategory;
import com.smartstock.desktop.notifications.model.NotificationReadFilter;
import com.smartstock.desktop.notifications.model.NotificationSeverity;
import com.smartstock.desktop.notifications.model.NotificationStatistics;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import javafx.application.Platform;

/** Notifications use the authenticated API in production; the repository constructor is for test fixtures. */
public final class NotificationService {
    private final MockNotificationRepository testRepository;
    private final BackendApi api;
    private volatile List<Notification> loaded = List.of();
    private volatile NotificationStatistics remoteStatistics = new NotificationStatistics(0, 0, 0, 0);

    public NotificationService(MockNotificationRepository repository) {
        testRepository = Objects.requireNonNull(repository);
        api = null;
    }

    public NotificationService(BackendApi api) {
        this.api = Objects.requireNonNull(api);
        testRepository = null;
    }

    public boolean isRemote() { return api != null; }

    public List<Notification> notifications() {
        return isRemote() ? loaded : testRepository.notifications();
    }

    public CompletableFuture<NotificationPageState> refresh(int page, int size, String search,
            NotificationCategory category, NotificationSeverity severity, NotificationReadFilter readFilter) {
        if (api == null) {
            List<Notification> rows = filter(search, category, severity, readFilter);
            return CompletableFuture.completedFuture(new NotificationPageState(rows, 1, rows.size(), page,
                    statistics()));
        }
        String type = types(category);
        String severityValue = severity == null ? null : severity.name();
        Boolean read = readFilter == null || readFilter == NotificationReadFilter.ALL ? null
                : readFilter == NotificationReadFilter.READ;
        return api.listNotifications(page, size, type, severityValue, read, null, search)
                .thenCombine(api.notificationSummary(), (result, summary) -> {
                    List<Notification> rows = result.content().stream().map(NotificationService::map).toList();
                    NotificationStatistics stats = new NotificationStatistics(
                            Math.toIntExact(Math.min(Integer.MAX_VALUE, summary.totalNotifications())),
                            Math.toIntExact(Math.min(Integer.MAX_VALUE, summary.unreadNotifications())),
                            Math.toIntExact(Math.min(Integer.MAX_VALUE, summary.criticalAlerts())),
                            Math.toIntExact(Math.min(Integer.MAX_VALUE, summary.readResolvedNotifications())));
                    onFx(() -> { loaded = rows; remoteStatistics = stats; });
                    return new NotificationPageState(rows, result.totalPages(), result.totalElements(),
                            result.number(), stats);
                });
    }

    public List<Notification> filter(String searchQuery, NotificationCategory category,
            NotificationSeverity severity, NotificationReadFilter readFilter) {
        List<Notification> source = notifications();
        String query = searchQuery == null ? "" : searchQuery.trim().toLowerCase(Locale.ROOT);
        NotificationReadFilter status = Objects.requireNonNull(readFilter, "readFilter");
        return source.stream()
                .filter(n -> query.isEmpty() || n.title().toLowerCase(Locale.ROOT).contains(query)
                        || n.description().toLowerCase(Locale.ROOT).contains(query))
                .filter(n -> category == null || n.category() == category)
                .filter(n -> severity == null || n.severity() == severity)
                .filter(n -> status == NotificationReadFilter.ALL
                        || (status == NotificationReadFilter.READ) == n.isRead())
                .sorted(Comparator.comparing(Notification::timestamp).reversed().thenComparing(Notification::id))
                .toList();
    }

    public CompletableFuture<Notification> markAsReadRemote(String id) {
        requireRemote();
        return api.markNotificationRead(Long.parseLong(id)).thenApply(info -> {
            Notification updated = map(info);
            updateLoaded(updated);
            return updated;
        });
    }

    public CompletableFuture<Integer> markAllAsReadRemote() {
        requireRemote();
        return api.markAllNotificationsRead().thenApply(count -> {
            loaded.forEach(Notification::markAsRead);
            return count;
        });
    }

    public CompletableFuture<Notification> resolveRemote(String id) {
        requireRemote();
        return api.resolveNotification(Long.parseLong(id)).thenApply(NotificationService::map);
    }

    public CompletableFuture<Integer> resolveAllRemote() {
        requireRemote();
        return api.resolveAllNotifications();
    }

    public boolean markAsRead(String id) {
        requireTestRepository();
        Notification notification = findById(id);
        if (notification == null || notification.isRead()) return false;
        notification.markAsRead();
        return true;
    }

    public int markAllAsRead() {
        requireTestRepository();
        int changed = 0;
        for (Notification n : testRepository.notifications()) if (!n.isRead()) { n.markAsRead(); changed++; }
        return changed;
    }

    public void clearAll() { requireTestRepository(); testRepository.clear(); }

    public NotificationStatistics statistics() {
        if (api != null) return remoteStatistics;
        List<Notification> all = testRepository.notifications();
        int unread = (int) all.stream().filter(n -> !n.isRead()).count();
        int critical = (int) all.stream().filter(n -> n.severity() == NotificationSeverity.CRITICAL).count();
        return new NotificationStatistics(all.size(), unread, critical, all.size() - unread);
    }

    private static Notification map(NotificationInfo info) {
        NotificationCategory category = category(info.type());
        NotificationSeverity severity = NotificationSeverity.valueOf(info.severity());
        String related = info.relatedEntityType() == null ? "Not applicable"
                : info.relatedEntityType() + (info.relatedEntityId() == null ? "" : " · #" + info.relatedEntityId());
        String action = switch (info.type()) {
            case "LOW_STOCK", "OUT_OF_STOCK" -> "Review the current stock and decide whether replenishment is needed.";
            case "PURCHASE_CREATED", "PURCHASE_STATUS" -> "Open the purchase record to review its current status.";
            case "SUPPLIER_ALERT" -> "Review the open purchase records before selecting another supplier.";
            case "STOCK_ADJUSTMENT" -> "Review the stock movement and confirm the physical count if needed.";
            case "EXPIRY_WARNING" -> "Inspect the affected lot and verify its recorded expiry date.";
            case "FESTIVAL_EVENT" -> "Review upcoming festival demand and adjust stock or procurement if needed.";
            default -> "Review this notification and take the appropriate action.";
        };
        LocalDateTime created = info.createdAt() == null ? LocalDateTime.now()
                : LocalDateTime.ofInstant(info.createdAt(), ZoneId.systemDefault());
        boolean read = info.readAt() != null;
        boolean resolved = info.resolvedAt() != null;
        return new Notification(Long.toString(info.id()), info.title(), info.message(), category, created, severity,
                related, (BigDecimal) null, null, action, read, resolved);
    }

    private static NotificationCategory category(String type) {
        return switch (type) {
            case "LOW_STOCK" -> NotificationCategory.LOW_STOCK;
            case "OUT_OF_STOCK" -> NotificationCategory.OUT_OF_STOCK;
            case "EXPIRY_WARNING" -> NotificationCategory.EXPIRY_WARNING;
            case "PURCHASE_CREATED", "PURCHASE_STATUS" -> NotificationCategory.PURCHASE_REMINDER;
            case "SUPPLIER_ALERT" -> NotificationCategory.SUPPLIER_ALERT;
            case "STOCK_ADJUSTMENT" -> NotificationCategory.SALES_INVENTORY;
            case "FESTIVAL_EVENT" -> NotificationCategory.FESTIVAL_EVENT;
            default -> NotificationCategory.AI_RECOMMENDATION;
        };
    }

    private static String types(NotificationCategory category) {
        if (category == null) return null;
        return switch (category) {
            case LOW_STOCK -> "LOW_STOCK";
            case OUT_OF_STOCK -> "OUT_OF_STOCK";
            case EXPIRY_WARNING -> "EXPIRY_WARNING";
            case PURCHASE_REMINDER -> "PURCHASE_CREATED,PURCHASE_STATUS";
            case SUPPLIER_ALERT -> "SUPPLIER_ALERT";
            case SALES_INVENTORY -> "STOCK_ADJUSTMENT";
            case AI_RECOMMENDATION -> "AI_RECOMMENDATION";
            case FESTIVAL_EVENT -> "FESTIVAL_EVENT";
        };
    }

    private void updateLoaded(Notification updated) {
        List<Notification> rows = new ArrayList<>(loaded);
        rows.removeIf(n -> n.id().equals(updated.id()));
        rows.add(updated);
        rows.sort(Comparator.comparing(Notification::timestamp).reversed().thenComparing(Notification::id));
        onFx(() -> loaded = List.copyOf(rows));
    }

    private Notification findById(String id) {
        return testRepository.findById(Objects.requireNonNull(id, "id")).orElse(null);
    }
    private void requireRemote() { if (api == null) throw new IllegalStateException("Authenticated notifications API is not configured."); }
    private void requireTestRepository() { if (testRepository == null) throw new IllegalStateException("Use the asynchronous notification API operation."); }
    private static void onFx(Runnable action) {
        try { if (Platform.isFxApplicationThread()) action.run(); else Platform.runLater(action); }
        catch (IllegalStateException noToolkit) { action.run(); }
    }

    public record NotificationPageState(List<Notification> notifications, int totalPages, long totalElements,
            int page, NotificationStatistics statistics) {
        public NotificationPageState { notifications = List.copyOf(notifications); }
    }
}
