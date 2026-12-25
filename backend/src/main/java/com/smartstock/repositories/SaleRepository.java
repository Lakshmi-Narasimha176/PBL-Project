package com.smartstock.repositories;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import com.smartstock.entities.Sale;
import org.springframework.data.repository.Repository;

public interface SaleRepository extends Repository<Sale, Long> {
    Optional<Sale> findByShop_IdAndId(Long shopId, Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.shop.id = :shopId and s.id = :saleId")
    Optional<Sale> lockByShopIdAndSaleId(@Param("shopId") Long shopId, @Param("saleId") Long saleId);

    List<Sale> findAllByShop_IdOrderBySoldAtDesc(Long shopId);

    Sale save(Sale sale);
    Page<Sale> findAllByShop_IdAndSoldAtGreaterThanEqualAndSoldAtLessThanOrderBySoldAtDesc(Long shopId, Instant from, Instant to, Pageable pageable);
    Page<Sale> findAllByShop_IdOrderBySoldAtDesc(Long shopId, Pageable pageable);
    @Query("select coalesce(sum(s.subtotal),0), coalesce(sum(s.discountAmount),0), coalesce(sum(s.taxAmount),0), coalesce(sum(s.totalAmount),0), count(s) from Sale s where s.shop.id=:shopId and s.soldAt>=:from and s.soldAt<:to")
    java.util.List<Object[]> summary(@Param("shopId") Long shopId, @Param("from") Instant from, @Param("to") Instant to);

    @Query("select function('date', s.soldAt), coalesce(sum(s.totalAmount), 0), count(s) "
            + "from Sale s where s.shop.id = :shopId and s.soldAt >= :from and s.soldAt < :to "
            + "group by function('date', s.soldAt) order by function('date', s.soldAt)")
    List<Object[]> dailyTotals(@Param("shopId") Long shopId, @Param("from") Instant from, @Param("to") Instant to);
}
