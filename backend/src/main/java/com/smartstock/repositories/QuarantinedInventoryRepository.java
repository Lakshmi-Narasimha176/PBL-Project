package com.smartstock.repositories;

import com.smartstock.entities.QuarantinedInventory;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface QuarantinedInventoryRepository extends Repository<QuarantinedInventory, Long> {
    QuarantinedInventory save(QuarantinedInventory quarantined);
    List<QuarantinedInventory> findAllByShop_IdOrderByQuarantinedAtDescIdDesc(Long shopId);
    List<QuarantinedInventory> findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(Long shopId, Long saleReturnId);
}
