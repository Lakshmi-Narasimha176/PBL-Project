package com.smartstock.notifications;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopNotification;
import com.smartstock.repositories.NotificationRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.ShopRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** Opt-in MySQL checks use only the dedicated smartstock_notifications_test schema. */
@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class NotificationsMySqlIntegrationTest {
    @Autowired ShopRepository shops;
    @Autowired ProductRepository products;
    @Autowired NotificationRepository notificationRepository;
    @Autowired NotificationService notifications;
    @Autowired PlatformTransactionManager transactionManager;

    private Shop shop;
    private Product product;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString();
        shop = shops.save(new Shop("Notification test " + suffix, "Integration test"));
        product = products.save(new Product(shop, "Rice " + suffix, "RICE-" + suffix, null, "kg", null,
                new BigDecimal("10"), new BigDecimal("5")));
    }

    @Test
    void persistsReadResolutionDeduplicationAndRepeatAlertLifecycle() {
        notifications.stockChanged(product, new BigDecimal("4"));
        var initial = notifications.list(shop.getId(), "LOW_STOCK", null, null, null, null, PageRequest.of(0, 20));
        assertEquals(1, initial.getTotalElements());
        ShopNotification first = initial.getContent().getFirst();
        assertEquals("LOW_STOCK", first.getType());

        ShopNotification read = notifications.markRead(shop.getId(), first.getId());
        assertNotNull(read.getReadAt());
        ShopNotification resolved = notifications.resolve(shop.getId(), first.getId());
        assertNotNull(resolved.getResolvedAt());
        assertNull(resolved.getDeduplicationKey());

        notifications.stockChanged(product, new BigDecimal("4"));
        var all = notifications.list(shop.getId(), "LOW_STOCK", null, null, null, null, PageRequest.of(0, 20));
        assertEquals(2, all.getTotalElements());
        assertEquals(1, all.getContent().stream().filter(n -> n.getResolvedAt() != null).count());
        assertEquals(1, all.getContent().stream().filter(n -> n.getResolvedAt() == null).count());

        int dismissed = notifications.resolveAll(shop.getId());
        assertEquals(1, dismissed);
        assertEquals(2, notifications.list(shop.getId(), "LOW_STOCK", null, null, true, null,
                PageRequest.of(0, 20)).getTotalElements());
        assertEquals(2, notificationRepository.countByShop_Id(shop.getId()));
    }

    @Test
    void shopQueriesAndDetailsCannotCrossShopBoundaries() {
        notifications.stockChanged(product, new BigDecimal("4"));
        Shop otherShop = shops.save(new Shop("Other notification test " + UUID.randomUUID(), "Integration test"));
        Product otherProduct = products.save(new Product(otherShop, "Milk " + UUID.randomUUID(), null, null, "unit",
                null, new BigDecimal("4"), new BigDecimal("2")));
        notifications.stockChanged(otherProduct, BigDecimal.ONE);
        var otherPage = notifications.list(otherShop.getId(), null, null, null, null, null, PageRequest.of(0, 20));
        Long foreignId = otherPage.getContent().getFirst().getId();

        assertEquals(1, notifications.list(shop.getId(), null, null, null, null, null,
                PageRequest.of(0, 20)).getTotalElements());
        assertThrows(NotificationNotFoundException.class, () -> notifications.get(shop.getId(), foreignId));
        assertThrows(NotificationNotFoundException.class, () -> notifications.markRead(shop.getId(), foreignId));
        assertThrows(NotificationNotFoundException.class, () -> notifications.resolve(shop.getId(), foreignId));
        assertEquals(1, notifications.summary(shop.getId()).totalNotifications());
        assertEquals(1, notifications.summary(otherShop.getId()).totalNotifications());
    }

    @Test
    void notificationWritesRollBackWithTheirOwningTransaction() {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThrows(IllegalStateException.class, () -> transaction.executeWithoutResult(status -> {
            notifications.purchaseCreated(shop, 999L, "test supplier");
            throw new IllegalStateException("Simulate business transaction rollback");
        }));

        assertEquals(0, notifications.list(shop.getId(), null, null, null, null, null, PageRequest.of(0, 20))
                .getTotalElements());
    }
}
