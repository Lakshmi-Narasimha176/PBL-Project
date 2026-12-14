package com.smartstock.repositories;

import com.smartstock.entities.ShopNotification;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends Repository<ShopNotification, Long> {
    ShopNotification save(ShopNotification notification);
    void delete(ShopNotification notification);
    Optional<ShopNotification> findByShop_IdAndId(Long shopId, Long id);
    Optional<ShopNotification> findFirstByShop_IdAndDeduplicationKeyAndResolvedAtIsNull(Long shopId, String key);
    List<ShopNotification> findAllByShop_IdAndTypeAndResolvedAtIsNull(Long shopId, String type);
    java.util.List<ShopNotification> findAllByShop_IdAndRelatedEntityTypeAndRelatedEntityIdAndResolvedAtIsNull(
            Long shopId, String relatedEntityType, Long relatedEntityId);

    @Query("select n from ShopNotification n where n.shop.id = :shopId "
            + "and n.type in :types "
            + "and (:severity is null or n.severity = :severity) "
            + "and (:readState is null or (:readState = true and n.readAt is not null) "
            + "or (:readState = false and n.readAt is null)) "
            + "and (:resolved is null or (:resolved = true and n.resolvedAt is not null) "
            + "or (:resolved = false and n.resolvedAt is null)) "
            + "and (:search is null or lower(n.title) like lower(concat('%', :search, '%')) "
            + "or lower(n.message) like lower(concat('%', :search, '%'))) "
            + "order by n.createdAt desc, n.id desc")
    Page<ShopNotification> search(@Param("shopId") Long shopId, @Param("types") java.util.List<String> types,
            @Param("severity") String severity,
            @Param("readState") Boolean readState, @Param("resolved") Boolean resolved,
            @Param("search") String search, Pageable pageable);

    long countByShop_Id(Long shopId);
    long countByShop_IdAndReadAtIsNullAndResolvedAtIsNull(Long shopId);
    long countByShop_IdAndSeverityAndResolvedAtIsNull(Long shopId, String severity);
    long countByShop_IdAndResolvedAtIsNotNull(Long shopId);

    @Modifying
    @Query("update ShopNotification n set n.readAt = :at where n.shop.id = :shopId and n.readAt is null")
    int markAllRead(@Param("shopId") Long shopId, @Param("at") Instant at);

    @Modifying
    @Query("update ShopNotification n set n.resolvedAt = :at, n.deduplicationKey = null "
            + "where n.shop.id = :shopId and n.resolvedAt is null")
    int resolveAll(@Param("shopId") Long shopId, @Param("at") Instant at);

    @Modifying
    @Query("delete from ShopNotification n where n.shop.id = :shopId and n.readAt is not null")
    int clearRead(@Param("shopId") Long shopId);
}
