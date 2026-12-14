package com.smartstock.repositories;

import com.smartstock.entities.MarketBulletin;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface MarketBulletinRepository extends Repository<MarketBulletin, Long> {
    MarketBulletin save(MarketBulletin bulletin);
    boolean existsByShop_IdAndDedupKey(Long shopId, String dedupKey);
    List<MarketBulletin> findTop50ByShop_IdOrderByPublishedAtDesc(Long shopId);
}
