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

    @Query(value = "SELECT COALESCE(SUM(a.quantity*a.unit_cost),0), COUNT(a.id), COUNT(a.unit_cost) "
            + "FROM sale_return_allocations a JOIN sale_return_items ri ON ri.shop_id=a.shop_id AND ri.id=a.sale_return_item_id "
            + "JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id "
            + "WHERE a.shop_id=:shopId AND r.status='APPROVED' AND a.disposition='RESTOCKED' "
            + "AND r.created_at>=:from AND r.created_at<:to", nativeQuery = true)
    List<Object[]> restockedReturnCostSummary(@Param("shopId") Long shopId,
            @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    @Query(value = "SELECT returned.product_id,returned.quantity,returned.subtotal,COALESCE(cost.amount,0), "
            + "COALESCE(cost.allocation_count,0),COALESCE(cost.known_count,0) FROM "
            + "(SELECT si.product_id,SUM(ri.approved_quantity) quantity,SUM(ri.subtotal_refunded) subtotal "
            + "FROM sale_return_items ri JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id "
            + "JOIN sale_items si ON si.shop_id=ri.shop_id AND si.id=ri.sale_item_id "
            + "WHERE ri.shop_id=:shopId AND r.status='APPROVED' AND r.created_at>=:from AND r.created_at<:to "
            + "GROUP BY si.product_id) returned LEFT JOIN "
            + "(SELECT si.product_id,SUM(a.quantity*a.unit_cost) amount,COUNT(a.id) allocation_count,COUNT(a.unit_cost) known_count "
            + "FROM sale_return_allocations a JOIN sale_return_items ri ON ri.shop_id=a.shop_id AND ri.id=a.sale_return_item_id "
            + "JOIN sale_returns r ON r.shop_id=ri.shop_id AND r.id=ri.sale_return_id "
            + "JOIN sale_items si ON si.shop_id=ri.shop_id AND si.id=ri.sale_item_id "
            + "WHERE a.shop_id=:shopId AND r.status='APPROVED' AND r.created_at>=:from AND r.created_at<:to "
            + "AND a.disposition='RESTOCKED' GROUP BY si.product_id) cost ON cost.product_id=returned.product_id", nativeQuery = true)
    List<Object[]> returnsByProduct(@Param("shopId") Long shopId,
            @Param("from") java.time.Instant from, @Param("to") java.time.Instant to);

    @Query("select i.product.id, i.product.name, i.product.sku, sum(i.quantity), sum(i.lineTotal), "
            + "coalesce(sum(i.quantity * i.unitCostAtSale), 0), count(i), count(i.unitCostAtSale) "
            + "from SaleItem i where i.shop.id = :shopId and i.sale.shop.id = :shopId "
            + "and i.sale.soldAt >= :from and i.sale.soldAt < :to "
            + "group by i.product.id, i.product.name, i.product.sku order by sum(i.quantity) desc")
    List<Object[]> profitabilityByProduct(@Param("shopId") Long shopId, @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to, org.springframework.data.domain.Pageable pageable);
}
