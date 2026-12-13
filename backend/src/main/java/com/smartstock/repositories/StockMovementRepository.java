package com.smartstock.repositories;

import java.util.List;
import java.math.BigDecimal;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface StockMovementRepository extends Repository<StockMovement, Long> {
    List<StockMovement> findAllByShop_IdAndProduct_IdOrderByCreatedAtDescIdDesc(Long shopId, Long productId);
    List<StockMovement> findAllByShop_IdOrderByCreatedAtAscIdAsc(Long shopId);

    List<StockMovement> findAllByShop_IdOrderByCreatedAtDesc(Long shopId);
    List<StockMovement> findAllByShop_IdAndPurchaseItem_Purchase_IdOrderByCreatedAtDesc(
            Long shopId, Long purchaseId);

    boolean existsByShop_IdAndProduct_IdAndMovementType(Long shopId, Long productId, StockMovementType movementType);

    @Query("select coalesce(sum(movement.quantityDelta), 0) from StockMovement movement "
            + "where movement.shop.id = :shopId and movement.product.id = :productId")
    BigDecimal sumQuantityByShopAndProduct(
            @Param("shopId") Long shopId,
            @Param("productId") Long productId);

    @Query("select movement.product.id as productId, sum(movement.quantityDelta) as quantity "
            + "from StockMovement movement where movement.shop.id = :shopId group by movement.product.id")
    List<ProductStockTotal> stockTotalsByShopId(@Param("shopId") Long shopId);

    StockMovement save(StockMovement stockMovement);
}
