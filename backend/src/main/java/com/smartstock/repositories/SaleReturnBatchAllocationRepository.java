package com.smartstock.repositories;

import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnBatchAllocation;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SaleReturnBatchAllocationRepository extends Repository<SaleReturnBatchAllocation, Long> {
    SaleReturnBatchAllocation save(SaleReturnBatchAllocation allocation);
    List<SaleReturnBatchAllocation> findAllByShopIdAndSaleReturnItemIdOrderByIdAsc(Long shopId, Long saleReturnItemId);

    @Query("select a from SaleReturnBatchAllocation a, SaleReturnItem ri, SaleReturn r "
            + "where a.shopId = :shopId and a.saleReturnItemId = ri.id and ri.saleReturn.id = r.id "
            + "and ri.saleItem.id = :saleItemId and r.status <> com.smartstock.entities.SaleReturn$ReturnStatus.REJECTED")
    List<SaleReturnBatchAllocation> selectActiveByShopAndSaleItem(
            @Param("shopId") Long shopId, @Param("saleItemId") Long saleItemId);
}
