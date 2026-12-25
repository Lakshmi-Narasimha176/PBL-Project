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
    @org.springframework.data.jpa.repository.Query("select case when count(p) > 0 then true else false end from MarketPrice p where p.shop.id = :shopId "
            + "and lower(p.commodity) = lower(:commodity) and lower(p.marketArea) = lower(:marketArea) "
            + "and lower(p.marketName) = lower(:marketName) and p.priceDate = :priceDate "
            + "and lower(p.source) = lower(:source) and lower(p.unit) = lower(:unit) "
            + "and p.currency = :currency and coalesce(p.priceDefinition, p.source) = :priceDefinition")
    boolean existsEquivalentObservation(@org.springframework.data.repository.query.Param("shopId") Long shopId,
            @org.springframework.data.repository.query.Param("commodity") String commodity,
            @org.springframework.data.repository.query.Param("marketArea") String marketArea,
            @org.springframework.data.repository.query.Param("marketName") String marketName,
            @org.springframework.data.repository.query.Param("priceDate") LocalDate priceDate,
            @org.springframework.data.repository.query.Param("source") String source,
            @org.springframework.data.repository.query.Param("unit") String unit,
            @org.springframework.data.repository.query.Param("currency") String currency,
            @org.springframework.data.repository.query.Param("priceDefinition") String priceDefinition);
}
