package com.smartstock.repositories;

import java.util.List;
import java.util.Optional;
import java.time.Instant;
import com.smartstock.entities.Purchase;
import com.smartstock.entities.PurchaseStatus;
import com.smartstock.entities.PaymentStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.Repository;

public interface PurchaseRepository extends Repository<Purchase, Long> {
    boolean existsByShop_IdAndInvoiceFingerprint(Long shopId, String fingerprint);
    Optional<Purchase> findByShop_IdAndId(Long shopId, Long id);

    List<Purchase> findAllByShop_IdOrderByPurchasedAtDesc(Long shopId);

    Page<Purchase> findAllByShop_IdAndSupplier_IdOrderByPurchasedAtDesc(Long shopId, Long supplierId, Pageable pageable);

    long countByShop_IdAndSupplier_IdAndStatusIn(Long shopId, Long supplierId, List<PurchaseStatus> statuses);

    List<Purchase> findAllByShop_IdAndSupplier_IdAndStatusOrderByReceivedAtDesc(
            Long shopId, Long supplierId, PurchaseStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select purchase from Purchase purchase where purchase.shop.id = :shopId and purchase.id = :purchaseId")
    Optional<Purchase> lockByShopIdAndPurchaseId(
            @Param("shopId") Long shopId, @Param("purchaseId") Long purchaseId);

    @Query(value = """
            select p.* from purchases p
            left join suppliers s on s.shop_id = p.shop_id and s.id = p.supplier_id
            where p.shop_id = :shopId
              and (:search is null or cast(p.id as char) like concat('%', :search, '%')
                   or lower(coalesce(p.invoice_number, '')) like lower(concat('%', :search, '%'))
                   or lower(coalesce(s.name, '')) like lower(concat('%', :search, '%')))
              and (:status is null or p.status = :status)
              and (:paymentStatus is null or p.payment_status = :paymentStatus)
              and (:from is null or p.purchased_at >= :from)
              and (:to is null or p.purchased_at < :to)
            order by case when :sort = 'date_asc' then p.purchased_at end asc,
                     case when :sort = 'amount_asc' then p.total_amount end asc,
                     case when :sort = 'amount_desc' then p.total_amount end desc,
                     p.purchased_at desc
            """,
            countQuery = """
            select count(*) from purchases p
            left join suppliers s on s.shop_id = p.shop_id and s.id = p.supplier_id
            where p.shop_id = :shopId
              and (:search is null or cast(p.id as char) like concat('%', :search, '%')
                   or lower(coalesce(p.invoice_number, '')) like lower(concat('%', :search, '%'))
                   or lower(coalesce(s.name, '')) like lower(concat('%', :search, '%')))
              and (:status is null or p.status = :status)
              and (:paymentStatus is null or p.payment_status = :paymentStatus)
              and (:from is null or p.purchased_at >= :from)
              and (:to is null or p.purchased_at < :to)
              and :sort is not null
            """,
            nativeQuery = true)
    Page<Purchase> search(
            @Param("shopId") Long shopId,
            @Param("search") String search,
            @Param("status") String status,
            @Param("paymentStatus") String paymentStatus,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("sort") String sort,
            Pageable pageable);

    long countByShop_IdAndStatus(Long shopId, PurchaseStatus status);
    long countByShop_IdAndStatusNot(Long shopId, PurchaseStatus status);
    long countByShop_Id(Long shopId);

    @Query("select coalesce(sum(p.totalAmount), 0) from Purchase p "
            + "where p.shop.id = :shopId and p.status <> :cancelled and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT and p.purchasedAt >= :from and p.purchasedAt < :to")
    java.math.BigDecimal sumAmount(
            @Param("shopId") Long shopId,
            @Param("cancelled") PurchaseStatus cancelled,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("select count(p) from Purchase p where p.shop.id = :shopId and p.status <> :cancelled and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT "
            + "and p.purchasedAt >= :from and p.purchasedAt < :to")
    long countForReport(@Param("shopId") Long shopId, @Param("cancelled") PurchaseStatus cancelled,
            @Param("from") Instant from, @Param("to") Instant to);

    @Query("select coalesce(sum(p.totalAmount), 0) from Purchase p "
            + "where p.shop.id = :shopId and p.status <> :cancelled and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT")
    java.math.BigDecimal sumAllAmounts(
            @Param("shopId") Long shopId, @Param("cancelled") PurchaseStatus cancelled);

    @Query("select count(p) from Purchase p where p.shop.id = :shopId and p.paymentStatus <> :paid "
            + "and p.status <> :cancelled and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT")
    long countUnpaid(
            @Param("shopId") Long shopId,
            @Param("paid") PaymentStatus paid,
            @Param("cancelled") PurchaseStatus cancelled);

    @Query("select function('date', p.purchasedAt), coalesce(sum(p.totalAmount), 0), count(p) "
            + "from Purchase p where p.shop.id = :shopId and p.status <> :cancelled and p.status <> com.smartstock.entities.PurchaseStatus.DRAFT "
            + "and p.purchasedAt >= :from and p.purchasedAt < :to "
            + "group by function('date', p.purchasedAt) order by function('date', p.purchasedAt)")
    List<Object[]> dailyTotals(
            @Param("shopId") Long shopId,
            @Param("cancelled") PurchaseStatus cancelled,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("select p from Purchase p where p.shop.id = :shopId and p.status in :statuses "
            + "order by p.purchasedAt desc")
    List<Purchase> findRecentByShop_IdAndStatusInOrderByPurchasedAtDesc(
            @Param("shopId") Long shopId, @Param("statuses") List<PurchaseStatus> statuses, Pageable pageable);

    Purchase save(Purchase purchase);
}
