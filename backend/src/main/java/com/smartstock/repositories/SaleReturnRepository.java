package com.smartstock.repositories;

import com.smartstock.entities.SaleReturn;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SaleReturnRepository extends Repository<SaleReturn, Long> {
    SaleReturn save(SaleReturn saleReturn);
    Optional<SaleReturn> findByShop_IdAndId(Long shopId, Long id);
    Optional<SaleReturn> findByShop_IdAndIdempotencyKey(Long shopId, String idempotencyKey);
    List<SaleReturn> findAllByShop_IdOrderByCreatedAtDescIdDesc(Long shopId);
    List<SaleReturn> findAllByShop_IdAndStatusOrderByCreatedAtDescIdDesc(Long shopId, SaleReturn.ReturnStatus status);
    List<SaleReturn> findAllByShop_IdAndSale_IdOrderByCreatedAtDescIdDesc(Long shopId, Long saleId);
    List<SaleReturn> findAllByShop_IdAndSale_IdAndStatusNot(Long shopId, Long saleId, SaleReturn.ReturnStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select sr from SaleReturn sr where sr.shop.id = :shopId and sr.id = :returnId")
    Optional<SaleReturn> lockByShopIdAndReturnId(@Param("shopId") Long shopId, @Param("returnId") Long returnId);

    @Query("select coalesce(sum(r.subtotalAmount), 0), coalesce(sum(r.discountAmount), 0), "
            + "coalesce(sum(r.taxAmount), 0), coalesce(sum(r.totalRefundAmount), 0), "
            + "coalesce(sum(r.cogsReversed), 0), count(r), count(r.cogsReversed) "
            + "from SaleReturn r where r.shop.id = :shopId "
            + "and r.status = com.smartstock.entities.SaleReturn$ReturnStatus.SETTLED "
            + "and r.settledAt >= :from and r.settledAt < :to")
    List<Object[]> settledSummary(@Param("shopId") Long shopId, @Param("from") Instant from, @Param("to") Instant to);
}
