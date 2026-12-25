package com.smartstock.repositories;

import com.smartstock.entities.SaleBatchAllocation;
import org.springframework.data.repository.Repository;

public interface SaleBatchAllocationRepository extends Repository<SaleBatchAllocation, Long> {
    SaleBatchAllocation save(SaleBatchAllocation allocation);
}
