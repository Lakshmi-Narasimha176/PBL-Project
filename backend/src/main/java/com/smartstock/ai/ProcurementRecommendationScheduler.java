package com.smartstock.ai;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.ShopOwner;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Recomputes procurement advice periodically and refreshes shop-scoped review notifications. */
@Component
public class ProcurementRecommendationScheduler {
    private static final Logger log = LoggerFactory.getLogger(ProcurementRecommendationScheduler.class);
    private final ShopOwnerRepository owners;
    private final ProductRepository products;
    private final AiIntegrationService ai;
    private final NotificationService notifications;
    private final boolean enabled;

    public ProcurementRecommendationScheduler(ShopOwnerRepository owners, ProductRepository products,
            AiIntegrationService ai, NotificationService notifications,
            @Value("${smartstock.procurement.notifications.enabled:true}") boolean enabled) {
        this.owners = owners;
        this.products = products;
        this.ai = ai;
        this.notifications = notifications;
        this.enabled = enabled;
    }

    @Scheduled(initialDelayString = "${smartstock.procurement.notifications.initial-delay-ms:120000}",
            fixedDelayString = "${smartstock.procurement.notifications.sync-interval-ms:21600000}")
    public void refreshRecommendations() {
        if (!enabled) return;
        for (ShopOwner owner : owners.findAll()) {
            if (owner.getShop() == null || owner.getShop().getId() == null) continue;
            ShopOwnerPrincipal principal = new ShopOwnerPrincipal(owner.getId(), owner.getShop().getId());
            try {
                refreshShop(principal, owner);
            } catch (Exception ex) {
                log.warn("Procurement recommendation refresh skipped for shop {}: {}",
                        owner.getShop().getId(), ex.getMessage());
            }
        }
    }

    void refreshShop(ShopOwnerPrincipal principal, ShopOwner owner) {
        var response = ai.procurementRecommendations(principal,
                new AiDtos.ProcurementRecommendationsRequest(null, 30, null, null));
        Map<Long, Product> catalog = new LinkedHashMap<>();
        for (Product product : products.findAllByShop_IdOrderByNameAsc(principal.shopId())) {
            catalog.put(product.getId(), product);
        }
        Set<Long> activeRecommendations = new LinkedHashSet<>();
        for (AiDtos.ProcurementRecommendation item : response.recommendations()) {
            BigDecimal quantity = item.suggestedQuantity();
            boolean actionable = quantity != null && quantity.signum() > 0
                    && !"no_action".equalsIgnoreCase(item.recommendationType());
            if (!actionable) continue;
            Product product = catalog.get(item.productId());
            if (product == null || !product.isActive()) continue;
            activeRecommendations.add(item.productId());
            notifications.procurementRecommendation(owner.getShop(), product.getId(), product.getName(), quantity,
                    product.getUnit(), item.suggestedSupplier(), item.supplierLeadTimeDays(), item.expectedCost(),
                    item.reason());
        }
        notifications.resolveStaleProcurementRecommendations(principal.shopId(), activeRecommendations);
    }
}
