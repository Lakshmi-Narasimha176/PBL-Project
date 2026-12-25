package com.smartstock.repositories;

import com.smartstock.entities.MarketSyncLog;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface MarketSyncLogRepository extends Repository<MarketSyncLog, Long> {
    MarketSyncLog save(MarketSyncLog syncLog);
    List<MarketSyncLog> findTop20ByShop_IdOrderBySyncedAtDesc(Long shopId);
}
