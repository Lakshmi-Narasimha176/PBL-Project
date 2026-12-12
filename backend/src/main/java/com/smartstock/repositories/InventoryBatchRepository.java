package com.smartstock.repositories;

import com.smartstock.entities.InventoryBatch;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

public interface InventoryBatchRepository extends Repository<InventoryBatch, Long> {
    InventoryBatch save(InventoryBatch batch);
    List<InventoryBatch> findAllByExpiryDateLessThanEqual(LocalDate expiryDate);
    List<InventoryBatch> findAllByShop_IdAndQuantityGreaterThan(Long shopId, java.math.BigDecimal quantity);
    Optional<InventoryBatch> findByShop_IdAndPurchaseItemId(Long shopId, Long purchaseItemId);
}
