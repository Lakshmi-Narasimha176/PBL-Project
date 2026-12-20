package com.smartstock.notifications;

import com.smartstock.ai.AiDtos;
import com.smartstock.ai.AiIntegrationService;
import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import java.time.LocalDate;
import java.time.ZoneId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically refreshes CAPI using each shop's current persisted stock and business records. */
@Component("notificationProcurementRecommendationScheduler")
public class ProcurementRecommendationScheduler {
    private static final Logger log = LoggerFactory.getLogger(ProcurementRecommendationScheduler.class);
    private static final int SHOP_PAGE_SIZE = 50;
    private final ShopOwnerRepository owners;
    private final AiIntegrationService analysis;
    private final NotificationService notifications;

    public ProcurementRecommendationScheduler(ShopOwnerRepository owners, AiIntegrationService analysis,
            NotificationService notifications) {
        this.owners = owners;
        this.analysis = analysis;
        this.notifications = notifications;
    }

    @Scheduled(cron = "${smartstock.ai.procurement-refresh-cron:0 0 6 * * *}", zone = "Asia/Kolkata")
    public void refreshRecommendations() {
        int pageIndex = 0;
        Page<ShopOwner> page;
        do {
            page = owners.findAllWithShop(PageRequest.of(pageIndex++, SHOP_PAGE_SIZE));
            for (ShopOwner owner : page.getContent()) refreshShop(owner);
        } while (page.hasNext());
    }

    private void refreshShop(ShopOwner owner) {
        if (owner.getShop() == null || owner.getShop().getId() == null || owner.getId() == null) return;
        try {
            AiDtos.ProcurementRecommendationsResponse response = analysis.procurementRecommendations(
                    new ShopOwnerPrincipal(owner.getId(), owner.getShop().getId()), null);
            LocalDate today = LocalDate.now(zone(owner.getShop().getTimezone()));
            response.recommendations().forEach(item -> notifications.procurementRecommendation(
                    owner.getShop(), item, today));
        } catch (RuntimeException failure) {
            // One shop's missing AI service or incomplete data must not block other tenants' scheduled refreshes.
            log.warn("Scheduled CAPI refresh failed for shop {}", owner.getShop().getId(), failure);
        }
    }

    private static ZoneId zone(String value) {
        try {
            return value == null || value.isBlank() ? ZoneId.of("Asia/Kolkata") : ZoneId.of(value);
        } catch (java.time.DateTimeException invalidZone) {
            return ZoneId.of("Asia/Kolkata");
        }
    }
}
