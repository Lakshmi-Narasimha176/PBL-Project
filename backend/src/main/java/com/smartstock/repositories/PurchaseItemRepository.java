package com.smartstock.repositories;

import java.util.List;
import com.smartstock.entities.PurchaseItem;
import org.springframework.data.repository.Repository;

public interface PurchaseItemRepository extends Repository<PurchaseItem, Long> {
    List<PurchaseItem> findAllByShop_IdAndPurchase_IdOrderByLineNumberAsc(Long shopId, Long purchaseId);

    PurchaseItem save(PurchaseItem purchaseItem);
}
