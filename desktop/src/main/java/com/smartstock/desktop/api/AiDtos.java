package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class AiDtos {
    private AiDtos() {
    }

    public record StatusResponse(
            String status,
            @JsonAlias("supported_capabilities")
            List<String> supportedCapabilities) {
    }

    public record InventoryRisk(
            @JsonAlias("product_id") Long productId,
            @JsonAlias("product_name") String productName,
            String sku,
            String unit,
            @JsonAlias("current_stock") BigDecimal currentStock,
            @JsonAlias("low_stock_threshold") BigDecimal lowStockThreshold,
            @JsonAlias("risk_type") String riskType,
            @JsonAlias("forecast_demand") BigDecimal forecastDemand,
            String reason,
            String confidence,
            @JsonAlias("data_sufficiency") String dataSufficiency) {
    }

    public record InventoryInsightsResponse(
            @JsonAlias("analyzed_at") String analyzedAt,
            @JsonAlias("product_count") int productCount,
            @JsonAlias("low_stock_count") int lowStockCount,
            @JsonAlias("out_of_stock_count") int outOfStockCount,
            List<InventoryRisk> risks) {
    }

    public record DemandForecastRequest(Long productId, Integer horizonDays) {
    }

    public record DemandForecastResponse(
            @JsonAlias("product_id") Long productId,
            @JsonAlias("forecast_horizon_days") int forecastHorizonDays,
            @JsonAlias("predicted_total_quantity") BigDecimal predictedTotalQuantity,
            String uncertainty,
            String confidence,
            @JsonAlias("data_sufficiency") String dataSufficiency,
            @JsonAlias("model_or_rule") String modelOrRule,
            @JsonAlias("accuracy_status") String accuracyStatus,
            String reason) {
    }

    public record ProcurementRecommendationsRequest(
            Integer leadTimeDays,
            Integer horizonDays,
            BigDecimal availableBudget) {
    }

    public record ProcurementRecommendation(
            @JsonAlias("product_id") Long productId,
            @JsonAlias("recommendation_type") String recommendationType,
            @JsonAlias("current_stock") BigDecimal currentStock,
            @JsonAlias("forecast_demand") BigDecimal forecastDemand,
            @JsonAlias("suggested_quantity") BigDecimal suggestedQuantity,
            String reason,
            String confidence,
            @JsonAlias("data_sufficiency") String dataSufficiency,
            @JsonAlias("model_or_rule") String modelOrRule) {
    }

    public record ProcurementRecommendationsResponse(
            @JsonAlias("analyzed_at") String analyzedAt,
            List<ProcurementRecommendation> recommendations) {
    }
}
