package com.smartstock.ai;

import static org.mockito.Mockito.*;

import com.smartstock.auth.ShopOwnerPrincipal;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class ProcurementRecommendationSchedulerTest {
    @Test
    void scheduledRefreshContinuesAfterTransientAiFailureAndSucceedsOnNextRun() {
        Shop shop = new Shop("Corner shop", "Address");
        ReflectionTestUtils.setField(shop, "id", 44L);
        ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
        ReflectionTestUtils.setField(owner, "id", 10L);
        Product product = new Product(shop, "Rice", "RICE", "kg", BigDecimal.TEN);
        ReflectionTestUtils.setField(product, "id", 5L);
        ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        AiIntegrationService ai = mock(AiIntegrationService.class);
        NotificationService notifications = mock(NotificationService.class);
        when(owners.findAll()).thenReturn(List.of(owner));
        when(products.findAllByShop_IdOrderByNameAsc(44L)).thenReturn(List.of(product));
        var recommendation = new AiDtos.ProcurementRecommendation(5L, "replenish", BigDecimal.ONE,
                BigDecimal.TEN, BigDecimal.valueOf(4), "Recovered", "medium", "sufficient", "forecast_plus_lead_time");
        when(ai.procurementRecommendations(any(), any()))
                .thenThrow(new AiIntegrationException("AI service unavailable"))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-12-20T00:00:00Z", List.of(recommendation)));
        ProcurementRecommendationScheduler scheduler = new ProcurementRecommendationScheduler(
                owners, products, ai, notifications, true);

        scheduler.refreshRecommendations();
        verifyNoInteractions(notifications);

        // Reconstruct the component as a fresh application instance would after a restart.
        ProcurementRecommendationScheduler recoveredScheduler = new ProcurementRecommendationScheduler(
                owners, products, ai, notifications, true);
        recoveredScheduler.refreshRecommendations();

        verify(notifications).procurementRecommendation(shop, 5L, "Rice", BigDecimal.valueOf(4), "kg",
                null, null, null, "Recovered");
        verify(notifications).resolveStaleProcurementRecommendations(44L, java.util.Set.of(5L));
        verify(ai, times(2)).procurementRecommendations(any(), any());
    }

    @Test
    void refreshesDeduplicatedReviewNotificationWithoutCreatingPurchase() {
        Shop shop = new Shop("Corner shop", "Address");
        ReflectionTestUtils.setField(shop, "id", 44L);
        ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
        Product product = new Product(shop, "Rice", "RICE", "kg", BigDecimal.TEN);
        ReflectionTestUtils.setField(product, "id", 5L);
        AiIntegrationService ai = mock(AiIntegrationService.class);
        ProductRepository products = mock(ProductRepository.class);
        NotificationService notifications = mock(NotificationService.class);
        var recommendation = new AiDtos.ProcurementRecommendation(5L, "replenish", BigDecimal.ONE,
                BigDecimal.TEN, BigDecimal.valueOf(4), "Lead-time demand exceeds stock.", "medium", "sufficient",
                "forecast_plus_lead_time");
        when(ai.procurementRecommendations(any(), any())).thenReturn(
                new AiDtos.ProcurementRecommendationsResponse("2026-12-14T00:00:00Z", List.of(recommendation)));
        when(products.findAllByShop_IdOrderByNameAsc(44L)).thenReturn(List.of(product));
        ProcurementRecommendationScheduler scheduler = new ProcurementRecommendationScheduler(
                mock(ShopOwnerRepository.class), products, ai, notifications, true);

        scheduler.refreshShop(new ShopOwnerPrincipal(10L, 44L), owner);

        verify(notifications).procurementRecommendation(shop, 5L, "Rice", BigDecimal.valueOf(4), "kg",
                null, null, null, "Lead-time demand exceeds stock.");
        verify(notifications).resolveStaleProcurementRecommendations(44L, java.util.Set.of(5L));
        verifyNoMoreInteractions(notifications);
    }
}
