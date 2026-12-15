package com.smartstock.repositories;

import com.smartstock.entities.InventoryBatch;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface InventoryBatchRepository extends Repository<InventoryBatch, Long> {
    InventoryBatch save(InventoryBatch batch);
    List<InventoryBatch> findAllByExpiryDateLessThanEqual(LocalDate expiryDate);
    List<InventoryBatch> findAllByExpiryDateLessThanEqualAndQuantityGreaterThan(
            LocalDate expiryDate, java.math.BigDecimal quantity);
    List<InventoryBatch> findAllByShop_IdAndQuantityGreaterThan(Long shopId, java.math.BigDecimal quantity);
    Optional<InventoryBatch> findByShop_IdAndPurchaseItemId(Long shopId, Long purchaseItemId);
    Optional<InventoryBatch> findByShop_IdAndId(Long shopId, Long id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select batch from InventoryBatch batch where batch.shop.id = :shopId and batch.id = :batchId")
    Optional<InventoryBatch> lockByShopIdAndBatchId(@Param("shopId") Long shopId, @Param("batchId") Long batchId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select batch from InventoryBatch batch where batch.shop.id = :shopId "
            + "and batch.product.id = :productId order by case when batch.expiryDate is null then 1 else 0 end, "
            + "batch.expiryDate asc, batch.createdAt asc, batch.id asc")
    List<InventoryBatch> lockAllByShopIdAndProductId(@Param("shopId") Long shopId,
            @Param("productId") Long productId);
}
