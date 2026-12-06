package com.smartstock.notifications;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.smartstock.entities.Product;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.NotificationRepository;

@Service
public class NotificationService {
    private final NotificationRepository notifications;
    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    @Transactional(readOnly = true)
    public Page<ShopNotification> list(Long shopId, String type, String severity, Boolean read,
            String search, Pageable pageable) {
        java.util.List<String> types = type == null || type.isBlank() ? null
                : java.util.Arrays.stream(type.split(",")).map(String::trim).filter(value -> !value.isBlank()).toList();
        return notifications.search(shopId, types, severity, read,
                search == null || search.isBlank() ? null : search.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public ShopNotification get(Long shopId, Long id) {
        return notifications.findByShop_IdAndId(shopId, id)
                .orElseThrow(NotificationNotFoundException::new);
    }

    @Transactional(readOnly = true)
    public long unreadCount(Long shopId) { return notifications.countByShop_IdAndReadAtIsNull(shopId); }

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
        if (notifications.deleteByShopAndId(shopId, id) != 1) throw new NotificationNotFoundException();
    }

    @Transactional
    public int clearRead(Long shopId) { return notifications.deleteRead(shopId); }

    @Transactional
    public void stockChanged(Product product, BigDecimal available) {
        String lowKey = "LOW_STOCK:" + product.getId();
        String outKey = "OUT_OF_STOCK:" + product.getId();
        Optional<ShopNotification> activeLow = notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(
                product.getShop().getId(), lowKey);
        Optional<ShopNotification> activeOut = notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(
                product.getShop().getId(), outKey);
        if (available.signum() == 0) {
            if (activeLow.isPresent()) {
                activeLow.get().resolve(Instant.now());
                notifications.save(activeLow.get());
            }
            if (activeOut.isEmpty()) create(product.getShop(), "OUT_OF_STOCK", "Product out of stock",
                    product.getName() + " is now out of stock.", "CRITICAL", "PRODUCT", product.getId(), outKey);
            return;
        }
        if (available.compareTo(product.getLowStockThreshold()) <= 0) {
            if (activeOut.isPresent()) {
                activeOut.get().resolve(Instant.now());
                notifications.save(activeOut.get());
            }
            if (activeLow.isEmpty()) create(product.getShop(), "LOW_STOCK", "Low stock: " + product.getName(),
                    product.getName() + " has " + available.stripTrailingZeros().toPlainString()
                            + " " + product.getUnit() + " remaining (minimum "
                            + product.getLowStockThreshold().stripTrailingZeros().toPlainString() + ").",
                    "WARNING", "PRODUCT", product.getId(), lowKey);
        } else {
            if (activeLow.isPresent()) {
                activeLow.get().resolve(Instant.now());
                notifications.save(activeLow.get());
            }
            if (activeOut.isPresent()) {
                activeOut.get().resolve(Instant.now());
                notifications.save(activeOut.get());
            }
        }
    }

    @Transactional
    public void purchaseStatus(Purchase purchase, String status) {
        String key = "PURCHASE_STATUS:" + status + ":" + purchase.getId();
        if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(purchase.getShop().getId(), key).isPresent()) return;
        create(purchase.getShop(), "PURCHASE_STATUS", "Purchase #" + purchase.getId() + " " + status.toLowerCase(),
                "Purchase #" + purchase.getId() + " status changed to " + status + ".",
                "INFO", "PURCHASE", purchase.getId(), key);
    }

    @Transactional
    public void purchaseCreated(Purchase purchase) {
        String key = "PURCHASE:" + purchase.getId();
        if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(purchase.getShop().getId(), key).isPresent()) return;
        String supplier = purchase.getSupplier() == null ? "No supplier" : purchase.getSupplier().getName();
        create(purchase.getShop(), "PURCHASE_STATUS", "Purchase #" + purchase.getId() + " recorded",
                supplier + " purchase for " + purchase.getTotalAmount().toPlainString() + " was recorded.",
                "INFO", "PURCHASE", purchase.getId(), key);
    }

    private void create(Shop shop, String type, String title, String message, String severity,
            String relatedEntityType, Long relatedEntityId, String key) {
        notifications.save(new ShopNotification(shop, type, title, message, severity,
                relatedEntityType, relatedEntityId, key));
    }
}
