package com.smartstock.repositories;

import com.smartstock.entities.SaleItemCostAllocation;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface SaleItemCostAllocationRepository extends Repository<SaleItemCostAllocation, Long> {
    SaleItemCostAllocation save(SaleItemCostAllocation allocation);
    List<SaleItemCostAllocation> findAllByShopIdAndSaleItemIdOrderByIdAsc(Long shopId, Long saleItemId);
}
