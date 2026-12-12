package com.smartstock.desktop.notifications.data;

import com.smartstock.desktop.notifications.model.Notification;
import com.smartstock.desktop.notifications.model.NotificationCategory;
import com.smartstock.desktop.notifications.model.NotificationSeverity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public final class MockNotificationRepository {
    private final List<Notification> notifications;

    public MockNotificationRepository() {
        this(createIllustrativeNotifications());
    }

    public MockNotificationRepository(List<Notification> notifications) {
        this.notifications = new ArrayList<>(Objects.requireNonNull(notifications));
    }

    public List<Notification> notifications() {
        return List.copyOf(notifications);
    }

    public Optional<Notification> findById(String id) {
        return notifications.stream().filter(notification -> notification.id().equals(id)).findFirst();
    }

    public void clear() {
        notifications.clear();
    }

    private static List<Notification> createIllustrativeNotifications() {
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = LocalDate.now();
        return List.of(
                new Notification("demo-001", "Rice stock has reached the minimum threshold.",
                        "Demo inventory shows 8 kg of Sona Masoori rice remaining, at its illustrative minimum threshold.",
                        NotificationCategory.LOW_STOCK, now.minusMinutes(8), NotificationSeverity.WARNING,
                        "Sona Masoori Rice · SKU RIC-104", 8, null,
                        "Review the rice stock level and consider planning a replenishment.", false),
                new Notification("demo-002", "Milk is approaching its expiry date.",
                        "Illustrative batch of 2 L toned milk is scheduled to expire in two days.",
                        NotificationCategory.EXPIRY_WARNING, now.minusMinutes(31), NotificationSeverity.WARNING,
                        "Toned Milk · Batch MIL-22", 14, today.plusDays(2),
                        "Inspect the batch and consider prioritizing its sale before the displayed expiry date.", false),
                new Notification("demo-003", "Purchase reminder: Reorder cooking oil.",
                        "The sample cooking oil stock is below the illustrative reorder point.",
                        NotificationCategory.PURCHASE_REMINDER, now.minusHours(2), NotificationSeverity.WARNING,
                        "Sunflower Cooking Oil · SKU OIL-018", 5, null,
                        "Review the supplier and quantities before creating any purchase order.", false),
                new Notification("demo-004", "Product is currently out of stock.",
                        "The demonstration stock count for whole wheat flour is zero.",
                        NotificationCategory.OUT_OF_STOCK, now.minusHours(3), NotificationSeverity.CRITICAL,
                        "Whole Wheat Flour · SKU FLR-031", 0, null,
                        "Check the shelf and stock records, then decide whether replenishment is needed.", false),
                new Notification("demo-005", "Supplier payment reminder.",
                        "A sample payment due date for Sunrise Foods is coming up this week.",
                        NotificationCategory.SUPPLIER_ALERT, now.minusHours(5), NotificationSeverity.INFORMATION,
                        "Sunrise Foods · Supplier SUP-008", null, null,
                        "Review the illustrative invoice and payment terms with your supplier records.", false),
                new Notification("demo-006", "High demand detected for a product.",
                        "This example recommendation describes a simulated increase in demand for packaged tea; it is not based on live sales.",
                        NotificationCategory.AI_RECOMMENDATION, now.minusHours(7), NotificationSeverity.INFORMATION,
                        "Assam Tea 500 g · SKU TEA-077", 21, null,
                        "Use this illustrative signal as a prompt to review recent sales and stock manually.", false),
                new Notification("demo-007", "Supplier delivery window updated.",
                        "A demonstration supplier update shows a delivery window shifted to Friday.",
                        NotificationCategory.SUPPLIER_ALERT, now.minusDays(1), NotificationSeverity.INFORMATION,
                        "Mehta Wholesale · Supplier SUP-003", null, null,
                        "Confirm the delivery schedule directly with the supplier before making plans.", true),
                new Notification("demo-008", "Inventory count review completed.",
                        "A sample cycle-count note records a small variance for the spice shelf.",
                        NotificationCategory.SALES_INVENTORY, now.minusDays(1).minusHours(3),
                        NotificationSeverity.INFORMATION, "Turmeric Powder · SKU SPC-011", 32, null,
                        "Compare the illustrative count with the next physical inventory review.", true),
                new Notification("demo-009", "Emergency stock alert: bottled water is unavailable.",
                        "The sample stock level for 1 L bottled water has reached zero.",
                        NotificationCategory.OUT_OF_STOCK, now.minusDays(2), NotificationSeverity.CRITICAL,
                        "Bottled Water 1 L · SKU WAT-001", 0, null,
                        "Verify the display and inventory records, then assess available replenishment options.", true),
                new Notification("demo-010", "Low-stock alert: detergent is running low.",
                        "Illustrative stock is close to the minimum level for laundry detergent.",
                        NotificationCategory.LOW_STOCK, now.minusDays(2).minusHours(4),
                        NotificationSeverity.WARNING, "Laundry Detergent 1 kg · SKU HOU-042", 4, null,
                        "Review the current stock and planned demand before scheduling a reorder.", true),
                new Notification("demo-011", "Sales and inventory summary is ready.",
                        "This example message shows how a general inventory update may appear in the centre.",
                        NotificationCategory.SALES_INVENTORY, now.minusDays(3),
                        NotificationSeverity.INFORMATION, "SmartStock Market · Sample store", null, null,
                        "Open the separate analytics prototype to explore its clearly labeled sample dataset.", true),
                new Notification("demo-012", "AI procurement suggestion: review lentil buffer stock.",
                        "A simulated recommendation suggests reviewing buffer stock for red lentils; no live analysis was performed.",
                        NotificationCategory.AI_RECOMMENDATION, now.minusDays(4),
                        NotificationSeverity.INFORMATION, "Red Lentils 1 kg · SKU PUL-006", 16, null,
                        "Compare the illustrative suggestion with your own demand and supplier lead-time information.", true),
                new Notification("demo-013", "Festival approaching: review expected demand.",
                        "An illustrative local festival event starts in seven days.",
                        NotificationCategory.FESTIVAL_EVENT, now.minusDays(1), NotificationSeverity.WARNING,
                        "Festival calendar · Sample event", null, today.plusDays(7),
                        "Review upcoming festival demand and adjust stock or procurement if needed.", false)
        );
    }
}
