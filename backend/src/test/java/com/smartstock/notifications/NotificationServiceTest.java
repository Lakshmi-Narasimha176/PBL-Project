package com.smartstock.notifications;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.NotificationRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class NotificationServiceTest {
    private final NotificationRepository repository = org.mockito.Mockito.mock(NotificationRepository.class);
    private final NotificationService service = new NotificationService(repository);

    @Test
    void createsOneActiveLowStockAlertAndResolvesItWhenStockRecovers() {
        Shop shop = new Shop("Corner Shop", "Pune");
        ReflectionTestUtils.setField(shop, "id", 100L);
        Product product = new Product(shop, "Rice", "RICE-1", null, "kg", null, BigDecimal.TEN,
                new BigDecimal("3"));
        ReflectionTestUtils.setField(product, "id", 7L);
        when(repository.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "LOW_STOCK:7"))
                .thenReturn(Optional.empty());

        service.stockChanged(product, new BigDecimal("2"));
        var saved = org.mockito.ArgumentCaptor.forClass(ShopNotification.class);
        verify(repository).save(saved.capture());
        ShopNotification alert = saved.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("LOW_STOCK", alert.getType());
        org.junit.jupiter.api.Assertions.assertEquals("WARNING", alert.getSeverity());
        org.junit.jupiter.api.Assertions.assertEquals("LOW_STOCK:7", alert.getDeduplicationKey());

        when(repository.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "LOW_STOCK:7"))
                .thenReturn(Optional.of(alert));
        service.stockChanged(product, BigDecimal.ONE);
        verify(repository, org.mockito.Mockito.times(1)).save(any(ShopNotification.class));

        service.stockChanged(product, new BigDecimal("5"));
        assertNotNull(alert.getResolvedAt());
        assertNull(alert.getDeduplicationKey());
        verify(repository, org.mockito.Mockito.times(3))
                .findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(eq(100L), eq("LOW_STOCK:7"));
        verify(repository, org.mockito.Mockito.times(1)).save(any(ShopNotification.class));
    }

    @Test
    void outOfStockAlertIsCriticalAndShopScoped() {
        Shop shop = new Shop("Corner Shop", "Pune");
        ReflectionTestUtils.setField(shop, "id", 100L);
        Product product = new Product(shop, "Milk", "MILK-1", null, "unit", null, BigDecimal.TEN, BigDecimal.ONE);
        ReflectionTestUtils.setField(product, "id", 9L);
        when(repository.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "OUT_OF_STOCK:9"))
                .thenReturn(Optional.empty());

        service.stockChanged(product, BigDecimal.ZERO);

        var saved = org.mockito.ArgumentCaptor.forClass(ShopNotification.class);
        verify(repository).save(saved.capture());
        org.junit.jupiter.api.Assertions.assertEquals("OUT_OF_STOCK", saved.getValue().getType());
        org.junit.jupiter.api.Assertions.assertEquals("CRITICAL", saved.getValue().getSeverity());
        org.junit.jupiter.api.Assertions.assertEquals(shop, saved.getValue().getShop());
    }

    @Test
    void festivalDemandAlertIsDeduplicatedAndResolvedWhenEventChanges() {
        Shop shop = new Shop("Corner Shop", "Pune");
        ReflectionTestUtils.setField(shop, "id", 100L);
        when(repository.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(
                100L, "FESTIVAL_DEMAND:55:7")).thenReturn(Optional.empty());

        service.festivalDemand(shop, 55L, 7L, "Rice", "Ugadi", LocalDate.parse("2027-04-01"),
                new BigDecimal("40.00"), new BigDecimal("3.5000"));
        var saved = org.mockito.ArgumentCaptor.forClass(ShopNotification.class);
        verify(repository).save(saved.capture());
        ShopNotification alert = saved.getValue();
        org.junit.jupiter.api.Assertions.assertEquals("FESTIVAL_DEMAND", alert.getType());
        org.junit.jupiter.api.Assertions.assertEquals("FESTIVAL_EVENT", alert.getRelatedEntityType());
        org.junit.jupiter.api.Assertions.assertEquals("FESTIVAL_DEMAND:55:7", alert.getDeduplicationKey());
        org.junit.jupiter.api.Assertions.assertTrue(alert.getMessage().contains("40% increase"));

        when(repository.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(
                100L, "FESTIVAL_DEMAND:55:7")).thenReturn(Optional.of(alert));
        service.festivalDemand(shop, 55L, 7L, "Rice", "Ugadi", LocalDate.parse("2027-04-01"),
                new BigDecimal("40.00"), new BigDecimal("3.5000"));
        when(repository.findAllByShop_IdAndRelatedEntityTypeAndRelatedEntityIdAndResolvedAtIsNull(
                100L, "FESTIVAL_EVENT", 55L)).thenReturn(List.of(alert));
        service.resolveFestivalEvent(100L, 55L);

        org.junit.jupiter.api.Assertions.assertNotNull(alert.getResolvedAt());
        org.junit.jupiter.api.Assertions.assertNull(alert.getDeduplicationKey());
        verify(repository, org.mockito.Mockito.times(2)).save(any(ShopNotification.class));
    }
}
