package com.smartstock.notifications;

import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.NotificationRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ExpiryNotificationScheduler {
    private final InventoryBatchRepository batches;
    private final NotificationRepository notifications;

    public ExpiryNotificationScheduler(InventoryBatchRepository batches, NotificationRepository notifications) {
        this.batches = batches;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelayString = "${smartstock.notifications.expiry-check-delay-ms:3600000}")
    @Transactional
    public void checkExpiringBatches() {
        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusDays(30);
        for (InventoryBatch batch : batches.findAllByExpiryDateLessThanEqualAndQuantityGreaterThan(
                horizon, BigDecimal.ZERO)) {
            long remaining = ChronoUnit.DAYS.between(today, batch.getExpiryDate());
            String stage = remaining < 0 ? "EXPIRED" : remaining <= 7 ? "EXPIRING_SOON" : "APPROACHING";
            String key = "EXPIRY_WARNING:" + stage + ":" + batch.getId();
            if (notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(
                    batch.getShop().getId(), key).isPresent()) continue;
            String batchLabel = batch.getBatchNumber() == null || batch.getBatchNumber().isBlank()
                    ? "" : " Batch " + batch.getBatchNumber();
            String message = batch.getProduct().getName() + batchLabel + " expires on "
                    + batch.getExpiryDate() + " (" + remaining + " days remaining). Available quantity: "
                    + batch.getQuantity().stripTrailingZeros().toPlainString() + ".";
            notifications.save(new ShopNotification(batch.getShop(), "EXPIRY_WARNING",
                    remaining < 0 ? "Expired product batch" : "Product batch expiry warning",
                    message, remaining < 0 ? "CRITICAL" : remaining <= 7 ? "WARNING" : "INFORMATION",
                    "PRODUCT", batch.getProduct().getId(), key));
        }
    }
}
