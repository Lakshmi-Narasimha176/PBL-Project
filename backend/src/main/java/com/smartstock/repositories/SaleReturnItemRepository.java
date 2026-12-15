package com.smartstock.repositories;

import com.smartstock.entities.SaleReturn;
import com.smartstock.entities.SaleReturnItem;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SaleReturnItemRepository extends Repository<SaleReturnItem, Long> {
    SaleReturnItem save(SaleReturnItem item);
    List<SaleReturnItem> findAllByShop_IdAndSaleReturn_IdOrderByIdAsc(Long shopId, Long saleReturnId);
    List<SaleReturnItem> findAllByShop_IdAndSaleItem_IdAndSaleReturn_StatusNot(
            Long shopId, Long saleItemId, SaleReturn.ReturnStatus excludedStatus);

    @Query("select i.product.id, coalesce(sum(i.quantity), 0), "
            + "coalesce(sum(i.grossAmount - i.discountAmount), 0), "
            + "coalesce(sum(i.cogsReversed), 0), count(i), count(i.cogsReversed) "
            + "from SaleReturnItem i where i.shop.id = :shopId "
            + "and i.saleReturn.status = com.smartstock.entities.SaleReturn$ReturnStatus.SETTLED "
            + "and i.saleReturn.settledAt >= :from and i.saleReturn.settledAt < :to "
            + "group by i.product.id")
    List<Object[]> settledByProduct(@Param("shopId") Long shopId, @Param("from") Instant from, @Param("to") Instant to);
}
