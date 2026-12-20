package com.smartstock.repositories;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
class ShopOwnerRepositoryMySqlTest {
    @Autowired private ShopRepository shops;
    @Autowired private ShopOwnerRepository owners;
    @Autowired private EntityManager entityManager;

    @Test
    void scheduledOwnerQueriesFetchShopBeforeRepositorySessionCloses() {
        String suffix = UUID.randomUUID().toString();
        Shop shop = shops.save(new Shop("Scheduler shop " + suffix, "Test location"));
        ShopOwner owner = owners.saveAndFlush(new ShopOwner(
                shop, "Scheduler owner", "scheduler-owner-" + suffix + "@example.test", "unused"));
        Long ownerId = owner.getId();
        Long shopId = shop.getId();
        String shopName = shop.getName();
        entityManager.clear();

        ShopOwner loaded = owners.findAllWithShop(PageRequest.of(0, 5000, Sort.by(Sort.Direction.DESC, "id"))).stream()
                .filter(candidate -> candidate.getId().equals(ownerId))
                .findFirst()
                .orElseThrow();

        assertTrue(Persistence.getPersistenceUtil().isLoaded(loaded, "shop"));
        assertEquals(shopId, loaded.getShop().getId());
        assertEquals(shopName, loaded.getShop().getName());
    }
}
