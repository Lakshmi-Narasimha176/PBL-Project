package com.smartstock.repositories;

import java.util.Optional;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import com.smartstock.entities.ShopNotification;

public interface NotificationRepository extends Repository<ShopNotification, Long> {
    ShopNotification save(ShopNotification notification);
    Optional<ShopNotification> findByShop_IdAndId(Long shopId, Long id);
    Optional<ShopNotification> findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(Long shopId, String deduplicationKey);

    @Query("select n from ShopNotification n where n.shop.id = :shopId "
            + "and (:types is null or n.type in :types) "
            + "and (:severity is null or n.severity = :severity) "
            + "and (:read is null or (:read = true and n.readAt is not null) or (:read = false and n.readAt is null)) "
            + "and (:search is null or lower(n.title) like lower(concat('%', :search, '%')) "
            + "or lower(n.message) like lower(concat('%', :search, '%'))) ")
    Page<ShopNotification> search(@Param("shopId") Long shopId, @Param("types") java.util.List<String> types,
            @Param("severity") String severity, @Param("read") Boolean read,
            @Param("search") String search, Pageable pageable);

    long countByShop_IdAndReadAtIsNull(Long shopId);

    @Modifying
    @Query("update ShopNotification n set n.readAt = :readAt where n.shop.id = :shopId and n.readAt is null")
    int markAllRead(@Param("shopId") Long shopId, @Param("readAt") java.time.Instant readAt);

    @Modifying
    @Query("update ShopNotification n set n.resolvedAt = :resolvedAt where n.shop.id = :shopId and n.resolvedAt is null")
    int resolveAll(@Param("shopId") Long shopId, @Param("resolvedAt") java.time.Instant resolvedAt);

    @Modifying
    @Query("delete from ShopNotification n where n.shop.id = :shopId and n.id = :id")
    int deleteByShopAndId(@Param("shopId") Long shopId, @Param("id") Long id);

    @Modifying
    @Query("delete from ShopNotification n where n.shop.id = :shopId and n.readAt is not null")
    int deleteRead(@Param("shopId") Long shopId);
}
