package com.smartstock.notifications;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.NotificationRepository;

@ExtendWith(MockitoExtension.class)
class NotificationServiceTest {
    @Mock private NotificationRepository notifications;
    private NotificationService service;
    private Shop shop;
    private Product product;

    @BeforeEach
    void setUp() {
        service = new NotificationService(notifications);
        shop = new Shop("Corner Shop", "Main Street");
        ReflectionTestUtils.setField(shop, "id", 100L);
        product = new Product(shop, "Rice", "RICE-1", "Food", "kg",
                BigDecimal.ONE, new BigDecimal("3.0000"), new BigDecimal("5.0000"));
        ReflectionTestUtils.setField(product, "id", 15L);
    }

    @Test
    void lowStockEventCreatesOneUnresolvedNotification() {
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "LOW_STOCK:15"))
                .thenReturn(Optional.empty());
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "OUT_OF_STOCK:15"))
                .thenReturn(Optional.empty());

        service.stockChanged(product, new BigDecimal("4.0000"));

        ArgumentCaptor<ShopNotification> captor = ArgumentCaptor.forClass(ShopNotification.class);
        verify(notifications).save(captor.capture());
        assertEquals("LOW_STOCK", captor.getValue().getType());
        assertEquals(15L, captor.getValue().getRelatedEntityId());
    }

    @Test
    void duplicateLowStockEventIsNotCreated() {
        ShopNotification existing = new ShopNotification(shop, "LOW_STOCK", "Low stock", "Remaining",
                "WARNING", "PRODUCT", 15L, "LOW_STOCK:15");
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "LOW_STOCK:15"))
                .thenReturn(Optional.of(existing));
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "OUT_OF_STOCK:15"))
                .thenReturn(Optional.empty());

        service.stockChanged(product, new BigDecimal("3.0000"));

        verify(notifications, never()).save(any(ShopNotification.class));
    }

    @Test
    void outOfStockCreatesCriticalNotificationAndDoesNotCreateLowStock() {
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "LOW_STOCK:15"))
                .thenReturn(Optional.empty());
        when(notifications.findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(100L, "OUT_OF_STOCK:15"))
                .thenReturn(Optional.empty());

        service.stockChanged(product, BigDecimal.ZERO);

        ArgumentCaptor<ShopNotification> captor = ArgumentCaptor.forClass(ShopNotification.class);
        verify(notifications).save(captor.capture());
        assertEquals("OUT_OF_STOCK", captor.getValue().getType());
        assertEquals("CRITICAL", captor.getValue().getSeverity());
    }
}
