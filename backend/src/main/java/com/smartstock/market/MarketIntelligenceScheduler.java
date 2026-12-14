package com.smartstock.market;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically refreshes market prices, commodity matching, supply bulletins, and prediction validations. */
@Component
public class MarketIntelligenceScheduler {
    private static final Logger log = LoggerFactory.getLogger(MarketIntelligenceScheduler.class);

    private final ShopOwnerRepository owners;
    private final MarketIntelligenceService intelligenceService;
    private final boolean enabled;

    public MarketIntelligenceScheduler(
            ShopOwnerRepository owners,
            MarketIntelligenceService intelligenceService,
            @Value("${smartstock.market.auto-sync.enabled:true}") boolean enabled) {
        this.owners = owners;
        this.intelligenceService = intelligenceService;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${smartstock.market.sync-interval-ms:21600000}")
    public void runScheduledMarketSync() {
        if (!enabled) {
            return;
        }
        for (ShopOwner owner : owners.findAllWithShop()) {
            if (owner.getShop() == null || owner.getShop().getId() == null) {
                continue;
            }
            ShopOwnerPrincipal principal = new ShopOwnerPrincipal(owner.getId(), owner.getShop().getId());
            try {
                intelligenceService.syncAllSources(principal, "SCHEDULED");
            } catch (Exception ex) {
                log.warn("Scheduled market sync skipped for shop {}: {}", owner.getShop().getId(), ex.getMessage());
            }
        }
    }
}
