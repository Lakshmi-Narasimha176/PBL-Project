package com.smartstock.repositories;

import com.smartstock.entities.MarketPrice;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface MarketPriceRepository extends Repository<MarketPrice, Long> {
    MarketPrice save(MarketPrice price);
    List<MarketPrice> findAllByShop_IdOrderByPriceDateDesc(Long shopId);
    boolean existsByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseAndMarketNameIgnoreCaseAndPriceDateAndUnitIgnoreCase(
            Long shopId, String commodity, String marketArea, String marketName, LocalDate priceDate, String unit);
    List<MarketPrice> findAllByShop_IdAndCommodityIgnoreCaseOrderByPriceDateDesc(Long shopId, String commodity);
    List<MarketPrice> findTop1000ByShop_IdAndCommodityIgnoreCaseAndPriceDateGreaterThanEqualOrderByPriceDateDesc(
            Long shopId, String commodity, LocalDate from);
    List<MarketPrice> findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseOrderByPriceDateDesc(Long shopId, String commodity, String marketArea);
    List<MarketPrice> findAllByShop_IdAndCommodityIgnoreCaseAndMarketAreaIgnoreCaseAndPriceDateBetweenOrderByPriceDateDesc(Long shopId, String commodity, String marketArea, LocalDate from, LocalDate to);
    boolean existsByShop_IdAndCommodityIgnoreCaseAndMarketNameIgnoreCaseAndPriceDateAndSourceIgnoreCase(
            Long shopId, String commodity, String marketName, LocalDate priceDate, String source);
}
