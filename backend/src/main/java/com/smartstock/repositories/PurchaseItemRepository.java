package com.smartstock.repositories;

import java.util.List;
import com.smartstock.entities.PurchaseItem;
import com.smartstock.entities.PurchaseStatus;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseItemRepository extends Repository<PurchaseItem, Long> {
    @Query("select coalesce(sum(i.quantity - i.receivedQuantity), 0) from PurchaseItem i where i.shop.id=:shopId and i.product.id=:productId and i.purchase.status in (com.smartstock.entities.PurchaseStatus.ORDERED, com.smartstock.entities.PurchaseStatus.PARTIALLY_RECEIVED)")
    java.math.BigDecimal outstandingQuantity(@Param("shopId") Long shopId, @Param("productId") Long productId);
    List<PurchaseItem> findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(Long shopId, Long purchaseId);
    List<PurchaseItem> findAllByShop_IdAndPurchase_IdInOrderByPurchase_IdAscLineNumberAsc(
            Long shopId, List<Long> purchaseIds);

    void deleteAllByShop_IdAndPurchase_Id(Long shopId, Long purchaseId);

    @Query("select i.purchase.id, count(i), coalesce(sum(i.quantity), 0) from PurchaseItem i "
            + "where i.shop.id = :shopId and i.purchase.id in :purchaseIds group by i.purchase.id")
    List<Object[]> countAndQuantityByPurchaseIds(
            @Param("shopId") Long shopId, @Param("purchaseIds") List<Long> purchaseIds);

    @Query("select i.product.id, coalesce(sum(i.quantity - i.receivedQuantity), 0) "
            + "from PurchaseItem i where i.shop.id = :shopId and i.purchase.shop.id = :shopId "
            + "and i.purchase.status in :statuses group by i.product.id")
    List<Object[]> outstandingQuantitiesByShop(
            @Param("shopId") Long shopId, @Param("statuses") List<PurchaseStatus> statuses);

    PurchaseItem save(PurchaseItem purchaseItem);
}
