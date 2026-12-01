package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import com.smartstock.entities.Purchase;
import org.springframework.data.repository.Repository;

public interface PurchaseRepository extends Repository<Purchase, Long> {
    Optional<Purchase> findByShop_IdAndId(Long shopId, Long id);

    List<Purchase> findAllByShop_IdOrderByPurchasedAtDesc(Long shopId);

    Purchase save(Purchase purchase);
}
