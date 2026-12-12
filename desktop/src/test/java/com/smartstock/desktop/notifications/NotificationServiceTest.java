package com.smartstock.desktop.notifications;

import com.smartstock.desktop.notifications.data.MockNotificationRepository;
import com.smartstock.desktop.notifications.model.Notification;
import com.smartstock.desktop.notifications.model.NotificationCategory;
import com.smartstock.desktop.notifications.model.NotificationReadFilter;
import com.smartstock.desktop.notifications.model.NotificationSeverity;
import com.smartstock.desktop.notifications.model.NotificationStatistics;
import com.smartstock.desktop.notifications.service.NotificationService;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.NotificationInfo;
import com.smartstock.desktop.api.NotificationPage;
import com.smartstock.desktop.api.NotificationSummary;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.CompletableFuture;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationServiceTest {
    private final NotificationService service = new NotificationService(new MockNotificationRepository());

    @Test
    void createsNotificationWithRequiredIllustrativeFields() {
        Notification notification = new Notification(
                "test-1", "Sample title", "Sample description", NotificationCategory.LOW_STOCK,
                LocalDateTime.now(), NotificationSeverity.WARNING, "Sample product", 4,
                null, "Review stock manually.", false);

        assertEquals("Sample title", notification.title());
        assertEquals(NotificationCategory.LOW_STOCK, notification.category());
        assertFalse(notification.isRead());
        assertThrows(IllegalArgumentException.class, () -> new Notification(
                "test-2", " ", "Description", NotificationCategory.LOW_STOCK,
                LocalDateTime.now(), NotificationSeverity.WARNING, "Product", null,
                null, "Action", false));
    }

    @Test
    void filtersByCategory() {
        List<Notification> filtered = service.filter("", NotificationCategory.SUPPLIER_ALERT,
                null, NotificationReadFilter.ALL);

        assertTrue(filtered.size() >= 2);
        assertTrue(filtered.stream().allMatch(item -> item.category() == NotificationCategory.SUPPLIER_ALERT));
    }

    @Test
    void filtersBySeverity() {
        List<Notification> filtered = service.filter("", null, NotificationSeverity.CRITICAL,
                NotificationReadFilter.ALL);

        assertTrue(filtered.size() >= 2);
        assertTrue(filtered.stream().allMatch(item -> item.severity() == NotificationSeverity.CRITICAL));
    }

    @Test
    void filtersByUnreadAndReadStatus() {
        List<Notification> unread = service.filter("", null, null, NotificationReadFilter.UNREAD);
        List<Notification> read = service.filter("", null, null, NotificationReadFilter.READ);

        assertTrue(unread.size() > 0);
        assertTrue(read.size() > 0);
        assertTrue(unread.stream().noneMatch(Notification::isRead));
        assertTrue(read.stream().allMatch(Notification::isRead));
    }

    @Test
    void searchesTitleAndDescriptionCaseInsensitively() {
        List<Notification> titleMatches = service.filter("rice stock", null, null, NotificationReadFilter.ALL);
        List<Notification> descriptionMatches = service.filter(
                "simulated increase in demand", null, null, NotificationReadFilter.ALL);

        assertEquals(1, titleMatches.size());
        assertEquals(1, descriptionMatches.size());
    }

    @Test
    void appliesCombinedFilters() {
        List<Notification> filtered = service.filter("stock", NotificationCategory.LOW_STOCK,
                NotificationSeverity.WARNING, NotificationReadFilter.UNREAD);

        assertEquals(1, filtered.size());
        assertEquals("demo-001", filtered.getFirst().id());
    }

    @Test
    void sortsResultsNewestFirst() {
        List<Notification> filtered = service.filter("", null, null, NotificationReadFilter.ALL);

        assertTrue(filtered.getFirst().timestamp().isAfter(filtered.getLast().timestamp()));
        assertTrue(filtered.getFirst().timestamp().isAfter(filtered.get(1).timestamp())
                || filtered.getFirst().timestamp().equals(filtered.get(1).timestamp()));
    }

    @Test
    void marksOneNotificationAsRead() {
        assertTrue(service.markAsRead("demo-001"));
        assertTrue(service.notifications().stream()
                .filter(item -> item.id().equals("demo-001")).findFirst().orElseThrow().isRead());
        assertFalse(service.markAsRead("demo-001"));
        assertFalse(service.markAsRead("missing"));
    }

    @Test
    void marksAllNotificationsAsRead() {
        int unreadBefore = service.statistics().unreadNotifications();

        assertEquals(unreadBefore, service.markAllAsRead());

        NotificationStatistics statistics = service.statistics();
        assertEquals(0, statistics.unreadNotifications());
        assertEquals(statistics.totalNotifications(), statistics.readResolvedNotifications());
        assertEquals(0, service.markAllAsRead());
    }

    @Test
    void clearsNotificationsAndShowsEmptyResults() {
        service.clearAll();

        assertTrue(service.notifications().isEmpty());
        assertTrue(service.filter("", null, null, NotificationReadFilter.ALL).isEmpty());
        assertEquals(new NotificationStatistics(0, 0, 0, 0), service.statistics());
    }

    @Test
    void emptyRepositoryHasNoFilteredResults() {
        NotificationService emptyService = new NotificationService(new MockNotificationRepository(List.of()));

        assertTrue(emptyService.filter("", null, null, NotificationReadFilter.ALL).isEmpty());
        assertEquals(0, emptyService.statistics().totalNotifications());
    }

    @Test
    void calculatesDashboardStatisticsFromCurrentReadState() {
        NotificationStatistics initial = service.statistics();
        assertEquals(12, initial.totalNotifications());
        assertEquals(6, initial.unreadNotifications());
        assertEquals(2, initial.criticalAlerts());
        assertEquals(6, initial.readResolvedNotifications());

        service.markAsRead("demo-001");

        assertEquals(5, service.statistics().unreadNotifications());
        assertEquals(7, service.statistics().readResolvedNotifications());
    }

    @Test
    void exposesAccessibleSeverityLabelsIconsAndStyleMapping() {
        assertEquals("Critical", NotificationSeverity.CRITICAL.label());
        assertEquals("!", NotificationSeverity.CRITICAL.icon());
        assertEquals("notification-severity-critical", NotificationSeverity.CRITICAL.styleClass());
        assertEquals("Warning", NotificationSeverity.WARNING.label());
        assertEquals("▲", NotificationSeverity.WARNING.icon());
        assertEquals("notification-severity-warning", NotificationSeverity.WARNING.styleClass());
        assertEquals("Information", NotificationSeverity.INFORMATION.label());
        assertNotNull(NotificationSeverity.INFORMATION.icon());
        assertEquals("notification-severity-information", NotificationSeverity.INFORMATION.styleClass());
    }

    @Test
    void mockDataCoversEveryCategorySeverityAndReadState() {
        List<Notification> notifications = service.notifications();

        assertTrue(notifications.stream().map(Notification::category).distinct().count()
                == NotificationCategory.values().length);
        assertTrue(notifications.stream().map(Notification::severity).distinct().count()
                == NotificationSeverity.values().length);
        assertTrue(notifications.stream().anyMatch(Notification::isRead));
        assertTrue(notifications.stream().anyMatch(notification -> !notification.isRead()));
        assertTrue(notifications.stream().anyMatch(notification -> notification.expiryDate() != null));
        assertTrue(notifications.stream().anyMatch(notification -> notification.stockQuantity() != null));
    }

    @Test
    void mapsAuthenticatedRowsAndKeepsServerInstantsInTheDesktopLocalZone() {
        Instant createdAt = Instant.parse("2026-12-06T08:00:00Z");
        NotificationInfo info = new NotificationInfo(17L, "LOW_STOCK", "Rice low", "Below threshold",
                "WARNING", "PRODUCT", 7L, createdAt, null, null);
        BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) -> {
                    if (method.getName().equals("listNotifications")) return CompletableFuture.completedFuture(
                            new NotificationPage(List.of(info), 1L, 1, 0, 20, null));
                    if (method.getName().equals("notificationSummary")) return CompletableFuture.completedFuture(
                            new NotificationSummary(1, 1, 0, 0));
                    return CompletableFuture.failedFuture(new UnsupportedOperationException(method.getName()));
                });

        NotificationService remote = new NotificationService(api);
        NotificationService.NotificationPageState state = remote.refresh(0, 20, "", null, null,
                NotificationReadFilter.ALL).join();

        assertEquals(1, state.notifications().size());
        assertEquals("17", state.notifications().getFirst().id());
        assertEquals(LocalDateTime.ofInstant(createdAt, ZoneId.systemDefault()),
                state.notifications().getFirst().timestamp());
        assertEquals(1, state.statistics().unreadNotifications());
    }

    @Test
    void festivalDemandNotificationsAppearInAiRecommendationsFilter() {
        NotificationInfo info = new NotificationInfo(18L, "FESTIVAL_DEMAND", "Ugadi demand", "Historical uplift",
                "INFORMATION", "FESTIVAL_EVENT", 55L, Instant.parse("2026-12-06T08:00:00Z"), null, null);
        java.util.concurrent.atomic.AtomicReference<String> requestedTypes = new java.util.concurrent.atomic.AtomicReference<>();
        BackendApi api = (BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) -> {
                    if (method.getName().equals("listNotifications")) {
                        requestedTypes.set((String) args[2]);
                        return CompletableFuture.completedFuture(new NotificationPage(List.of(info), 1L, 1, 0, 20, null));
                    }
                    if (method.getName().equals("notificationSummary")) {
                        return CompletableFuture.completedFuture(new NotificationSummary(1, 1, 0, 0));
                    }
                    return CompletableFuture.failedFuture(new UnsupportedOperationException(method.getName()));
                });

        NotificationService remote = new NotificationService(api);
        var state = remote.refresh(0, 20, "", NotificationCategory.AI_RECOMMENDATION, null,
                NotificationReadFilter.ALL).join();

        assertEquals("AI_RECOMMENDATION,FESTIVAL_DEMAND", requestedTypes.get());
        assertEquals(NotificationCategory.AI_RECOMMENDATION, state.notifications().getFirst().category());
        assertEquals("18", state.notifications().getFirst().id());
    }
}
