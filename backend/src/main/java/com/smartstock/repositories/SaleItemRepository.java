package com.smartstock.repositories;

import java.util.List;
import com.smartstock.entities.SaleItem;
import org.springframework.data.repository.Repository;

public interface SaleItemRepository extends Repository<SaleItem, Long> {
    List<SaleItem> findAllByShop_IdAndSale_IdOrderByLineNumberAsc(Long shopId, Long saleId);
    List<SaleItem> findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(Long shopId, Long productId);
    List<SaleItem> findAllByShop_IdOrderBySale_SoldAtAsc(Long shopId);

    SaleItem save(SaleItem saleItem);
    List<SaleItem> saveAll(Iterable<SaleItem> items);
}
