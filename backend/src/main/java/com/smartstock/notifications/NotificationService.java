package com.smartstock.notifications;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.ai.AiDtos;
import com.smartstock.repositories.NotificationRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) { this.notifications = notifications; }

    @Transactional(readOnly = true)
    public Page<ShopNotification> list(Long shopId, String type, String severity, Boolean read, Boolean resolved,
            String search, Pageable pageable) {
        java.util.List<String> types = normalizeTypes(type);
        String normalizedSeverity = normalizeSeverity(severity);
        String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
        return notifications.search(shopId, types, normalizedSeverity, read, resolved, normalizedSearch, pageable);
    }

    @Transactional(readOnly = true)
    public ShopNotification get(Long shopId, Long id) {
        return notifications.findByShop_IdAndId(shopId, id).orElseThrow(NotificationNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public NotificationSummaryResponse summary(Long shopId) {
        long total = notifications.countByShop_Id(shopId);
        long unread = notifications.countByShop_IdAndReadAtIsNullAndResolvedAtIsNull(shopId);
        long critical = notifications.countByShop_IdAndSeverityAndResolvedAtIsNull(shopId, "CRITICAL");
        return new NotificationSummaryResponse(total, unread, critical, total - unread);
    }

    @Transactional
    public ShopNotification markRead(Long shopId, Long id) {
        ShopNotification notification = get(shopId, id);
        notification.markRead(Instant.now());
        return notifications.save(notification);
    }

    @Transactional
    public int markAllRead(Long shopId) { return notifications.markAllRead(shopId, Instant.now()); }

    @Transactional
    public void delete(Long shopId, Long id) {
        notifications.delete(get(shopId, id));
    }

    @Transactional
    public int clearRead(Long shopId) { return notifications.clearRead(shopId); }

    @Transactional
    public ShopNotification resolve(Long shopId, Long id) {
        ShopNotification notification = get(shopId, id);
        notification.resolve(Instant.now());
        return notifications.save(notification);
    }

    @Transactional
    public int resolveAll(Long shopId) { return notifications.resolveAll(shopId, Instant.now()); }

    @Transactional
    public void stockChanged(Product product, BigDecimal available) {
        Long shopId = product.getShop().getId();
        String outKey = "OUT_OF_STOCK:" + product.getId();
        String lowKey = "LOW_STOCK:" + product.getId();
        if (available.signum() <= 0) {
            resolveActive(shopId, lowKey);
            ensureActive(product, "OUT_OF_STOCK", outKey, product.getName() + " is out of stock",
                    "Available stock for " + product.getName() + " is " + quantity(available) + " " + product.getUnit() + ".",
                    "CRITICAL", available);
        } else {
            resolveActive(shopId, outKey);
            BigDecimal threshold = product.getLowStockThreshold();
            if (threshold != null && threshold.signum() > 0 && available.compareTo(threshold) <= 0) {
                ensureActive(product, "LOW_STOCK", lowKey, product.getName() + " is low on stock",
                        "Available stock for " + product.getName() + " is " + quantity(available) + " "
                                + product.getUnit() + ", at or below its configured threshold of "
                                + quantity(threshold) + ".",
                        "WARNING", available);
            } else {
                resolveActive(shopId, lowKey);
            }
        }
    }

    @Transactional
    public void recordStockAdjustment(Product product, BigDecimal delta, BigDecimal current) {
        event(product.getShop(), "STOCK_ADJUSTMENT", "Stock adjusted: " + product.getName(),
                "A stock adjustment of " + quantity(delta) + " " + product.getUnit()
                        + " was recorded. Current stock is " + quantity(current) + ".",
                "INFORMATION", "PRODUCT", product.getId(), null);
    }

    @Transactional
    public void purchaseCreated(Shop shop, Long purchaseId, String supplierName) {
        String supplier = supplierName == null ? "without a supplier" : "from " + supplierName;
        event(shop, "PURCHASE_CREATED", "Purchase draft created",
                "Purchase #" + purchaseId + " " + supplier + " was saved.",
                "INFORMATION", "PURCHASE", purchaseId, null);
    }

    @Transactional
    public void purchaseStatusChanged(Shop shop, Long purchaseId, String status, String detail) {
        event(shop, "PURCHASE_STATUS", "Purchase " + status.toLowerCase(Locale.ROOT),
                "Purchase #" + purchaseId + " " + detail,
                "INFORMATION", "PURCHASE", purchaseId, null);
    }

    @Transactional
    public void supplierDeactivated(Shop shop, Long supplierId, String name, long openPurchases) {
        event(shop, "SUPPLIER_ALERT", "Supplier deactivated with open purchases",
                name + " was deactivated while " + openPurchases + " purchase(s) remain open. Review those records.",
                "WARNING", "SUPPLIER", supplierId, null);
    }

    @Transactional
    public void festivalDemand(Shop shop, Long eventId, Long productId, String productName,
            String eventName, LocalDate startDate, BigDecimal changePercent, BigDecimal additionalQuantity) {
        String key = "FESTIVAL_DEMAND:" + eventId + ":" + productId;
        if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(shop.getId(), key).isPresent()) return;
        event(shop, "FESTIVAL_DEMAND", "Festival demand signal: " + productName,
                "Historical " + eventName + " sales indicate a " + changePercent.stripTrailingZeros().toPlainString()
                        + "% increase in demand. Estimated additional demand is "
                        + additionalQuantity.stripTrailingZeros().toPlainString() + " units from " + startDate + ".",
                "WARNING", "FESTIVAL_EVENT", eventId, key);
    }

    @Transactional
    public void procurementRecommendation(Shop shop, AiDtos.ProcurementRecommendation recommendation,
            LocalDate analyzedDate) {
        if (recommendation == null || recommendation.productId() == null
                || recommendation.suggestedQuantity() == null
                || recommendation.suggestedQuantity().signum() <= 0) return;
        String key = "AI_RECOMMENDATION:" + recommendation.productId() + ":" + analyzedDate;
        if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(shop.getId(), key).isPresent()) return;
        StringBuilder message = new StringBuilder("CAPI recommends ordering ")
                .append(quantity(recommendation.suggestedQuantity())).append(" units.");
        if (recommendation.suggestedSupplier() != null) message.append(" Suggested supplier: ")
                .append(recommendation.suggestedSupplier()).append(".");
        if (recommendation.expectedCost() != null) message.append(" Estimated cost: ₹")
                .append(recommendation.expectedCost().stripTrailingZeros().toPlainString()).append(".");
        if (recommendation.stockCoverageDays() != null && recommendation.supplierLeadTimeDays() != null
                && recommendation.stockCoverageDays().compareTo(BigDecimal.valueOf(recommendation.supplierLeadTimeDays())) < 0) {
            message.append(" Delay risk: estimated stock coverage is ")
                    .append(recommendation.stockCoverageDays().stripTrailingZeros().toPlainString())
                    .append(" days, below the supplier lead time of ")
                    .append(recommendation.supplierLeadTimeDays()).append(" days.");
        } else {
            message.append(" Delay consequences could not be estimated reliably from current stock coverage and lead-time data.");
        }
        if (recommendation.reason() != null && !recommendation.reason().isBlank()) {
            message.append(" Reason: ").append(recommendation.reason().trim());
        }
        String detail = message.length() > 1190 ? message.substring(0, 1187) + "..." : message.toString();
        notifications.save(new ShopNotification(shop, "AI_RECOMMENDATION", "CAPI purchase recommendation",
                detail, "INFORMATION", "PRODUCT", recommendation.productId(), key));
    }

    @Transactional
    public void resolveFestivalEvent(Long shopId, Long eventId) {
        for (ShopNotification notification : notifications
                .findAllByShop_IdAndRelatedEntityTypeAndRelatedEntityIdAndResolvedAtIsNull(
                        shopId, "FESTIVAL_EVENT", eventId)) {
            notification.resolve(Instant.now());
            notifications.save(notification);
        }
    }

    private void ensureActive(Product product, String type, String key, String title, String message,
            String severity, BigDecimal stock) {
        Long shopId = product.getShop().getId();
        if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(shopId, key).isPresent()) return;
        event(product.getShop(), type, title, message, severity, "PRODUCT", product.getId(), key);
    }

    private void resolveActive(Long shopId, String key) {
        notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(shopId, key)
                .ifPresent(notification -> notification.resolve(Instant.now()));
    }

    private void event(Shop shop, String type, String title, String message, String severity,
            String entityType, Long entityId, String key) {
        notifications.save(new ShopNotification(shop, type, title, message, severity, entityType, entityId, key));
    }

    private static java.util.List<String> normalizeTypes(String type) {
        java.util.Set<String> supported = java.util.Set.of("LOW_STOCK", "OUT_OF_STOCK", "EXPIRY_WARNING",
                "PURCHASE_CREATED", "PURCHASE_STATUS", "SUPPLIER_ALERT", "STOCK_ADJUSTMENT",
                "AI_RECOMMENDATION", "FESTIVAL_EVENT", "FESTIVAL_DEMAND", "MARKET_PRICE_ALERT", "SYSTEM");
        if (type == null || type.isBlank()) return java.util.List.copyOf(supported);
        java.util.List<String> selected = java.util.Arrays.stream(type.split(","))
                .map(value -> value.trim().toUpperCase(Locale.ROOT)).distinct().toList();
        if (selected.isEmpty() || !supported.containsAll(selected)) {
            throw new InvalidNotificationRequestException("Unknown notification type.");
        }
        return selected;
    }

    private static String normalizeSeverity(String severity) {
        if (severity == null || severity.isBlank()) return null;
        String normalized = severity.trim().toUpperCase(Locale.ROOT);
        if (!java.util.Set.of("CRITICAL", "WARNING", "INFORMATION").contains(normalized)) {
            throw new InvalidNotificationRequestException("Unknown notification severity.");
        }
        return normalized;
    }

    private static String quantity(BigDecimal value) { return value.stripTrailingZeros().toPlainString(); }
}
