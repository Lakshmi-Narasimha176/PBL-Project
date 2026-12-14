package com.smartstock.repositories;

import com.smartstock.entities.MarketPricePrediction;
import java.util.List;
import org.springframework.data.repository.Repository;

public interface MarketPricePredictionRepository extends Repository<MarketPricePrediction, Long> {
    MarketPricePrediction save(MarketPricePrediction prediction);
    List<MarketPricePrediction> findTop50ByShop_IdOrderByCreatedAtDesc(Long shopId);
    List<MarketPricePrediction> findAllByShop_IdAndValidationStatus(Long shopId, String validationStatus);
}
