package com.smartstock.repositories;

import java.util.List;
import com.smartstock.entities.SaleItem;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface SaleItemRepository extends Repository<SaleItem, Long> {
    List<SaleItem> findAllByShop_IdAndSale_IdOrderByLineNumberAsc(Long shopId, Long saleId);
    List<SaleItem> findAllByShop_IdAndSale_IdInOrderBySale_IdAscLineNumberAsc(Long shopId, List<Long> saleIds);
    List<SaleItem> findAllByShop_IdAndProduct_IdOrderBySale_SoldAtAsc(Long shopId, Long productId);
    List<SaleItem> findAllByShop_IdOrderBySale_SoldAtAsc(Long shopId);

    @Query("select i.product.id, coalesce(sum(i.quantity), 0) from SaleItem i "
            + "where i.shop.id = :shopId and i.sale.shop.id = :shopId "
            + "and i.sale.soldAt >= :from and i.sale.soldAt < :to and i.product.id in :productIds "
            + "group by i.product.id")
    List<Object[]> quantitiesByProductAndPeriod(@Param("shopId") Long shopId,
            @Param("from") java.time.Instant from, @Param("to") java.time.Instant to,
            @Param("productIds") List<Long> productIds);

    SaleItem save(SaleItem saleItem);
    List<SaleItem> saveAll(Iterable<SaleItem> items);

    @Query("select i.product.id, i.product.name, i.product.sku, sum(i.quantity), sum(i.lineTotal) "
            + "from SaleItem i where i.shop.id = :shopId and i.sale.shop.id = :shopId "
            + "and i.sale.soldAt >= :from and i.sale.soldAt < :to "
            + "group by i.product.id, i.product.name, i.product.sku order by sum(i.quantity) desc")
    List<Object[]> topSelling(@Param("shopId") Long shopId, @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to, org.springframework.data.domain.Pageable pageable);

    @Query("select coalesce(sum(i.quantity * i.unitCostAtSale), 0), count(i), count(i.unitCostAtSale) "
            + "from SaleItem i where i.shop.id = :shopId and i.sale.shop.id = :shopId "
            + "and i.sale.soldAt >= :from and i.sale.soldAt < :to")
    List<Object[]> costSummary(@Param("shopId") Long shopId, @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to);

    @Query("select i.product.id, i.product.name, i.product.sku, sum(i.quantity), sum(i.lineTotal), "
            + "coalesce(sum(i.quantity * i.unitCostAtSale), 0), count(i), count(i.unitCostAtSale) "
            + "from SaleItem i where i.shop.id = :shopId and i.sale.shop.id = :shopId "
            + "and i.sale.soldAt >= :from and i.sale.soldAt < :to "
            + "group by i.product.id, i.product.name, i.product.sku order by sum(i.quantity) desc")
    List<Object[]> profitabilityByProduct(@Param("shopId") Long shopId, @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to, org.springframework.data.domain.Pageable pageable);
}
