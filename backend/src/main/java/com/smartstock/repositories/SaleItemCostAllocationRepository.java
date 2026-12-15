package com.smartstock.repositories;

import com.smartstock.entities.SaleItemCostAllocation;
import org.springframework.data.repository.Repository;

public interface SaleItemCostAllocationRepository extends Repository<SaleItemCostAllocation, Long> {
    SaleItemCostAllocation save(SaleItemCostAllocation allocation);
}
