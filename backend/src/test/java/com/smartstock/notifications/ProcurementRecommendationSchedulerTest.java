package com.smartstock.notifications;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.ai.AiDtos;
import com.smartstock.ai.AiIntegrationService;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.repositories.ShopOwnerRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

class ProcurementRecommendationSchedulerTest {
    @Test
    void refreshesEachShopAndPublishesOnlyActionableSuggestions() {
        ShopOwnerRepository owners = mock(ShopOwnerRepository.class);
        AiIntegrationService analysis = mock(AiIntegrationService.class);
        NotificationService notifications = mock(NotificationService.class);
        Shop shop = new Shop("Shop", "Location");
        ReflectionTestUtils.setField(shop, "id", 42L);
        ShopOwner owner = new ShopOwner(shop, "Owner", "owner@example.test", "hash");
        ReflectionTestUtils.setField(owner, "id", 7L);
        when(owners.findAllWithShop(any(PageRequest.class))).thenReturn(new PageImpl<>(List.of(owner)));
        AiDtos.ProcurementRecommendation recommendation = new AiDtos.ProcurementRecommendation(
                12L, "REPLENISH", BigDecimal.ONE, BigDecimal.TEN, new BigDecimal("4"),
                "Observed demand exceeds available stock.", "medium", "sufficient", "weighted-history");
        when(analysis.procurementRecommendations(any(), any()))
                .thenReturn(new AiDtos.ProcurementRecommendationsResponse("2026-12-14", List.of(recommendation)));

        new ProcurementRecommendationScheduler(owners, analysis, notifications).refreshRecommendations();

        verify(analysis).procurementRecommendations(any(), any());
        verify(notifications).procurementRecommendation(org.mockito.ArgumentMatchers.eq(shop),
                org.mockito.ArgumentMatchers.eq(recommendation), any());
    }
}
