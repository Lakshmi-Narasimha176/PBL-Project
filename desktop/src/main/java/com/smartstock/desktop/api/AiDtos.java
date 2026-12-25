package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonAlias;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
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
            @JsonAlias("data_sufficiency") String dataSufficiency,
            @JsonAlias("stock_coverage_days") BigDecimal stockCoverageDays,
            @JsonAlias("predicted_stockout_date") LocalDate predictedStockoutDate,
            @JsonAlias("movement_status") String movementStatus,
            @JsonAlias("excess_quantity") BigDecimal excessQuantity,
            @JsonAlias("expiry_risk_quantity") BigDecimal expiryRiskQuantity,
            @JsonAlias("estimated_wastage_cost") BigDecimal estimatedWastageCost,
            @JsonAlias("expiry_risks") List<Map<String, Object>> expiryRisks,
            @JsonAlias("actionable_alerts") List<String> actionableAlerts,
            @JsonAlias("capi_risk_cost") BigDecimal capiRiskCost) {
        public InventoryRisk(Long productId, String productName, String sku, String unit,
                BigDecimal currentStock, BigDecimal lowStockThreshold, String riskType,
                BigDecimal forecastDemand, String reason, String confidence, String dataSufficiency) {
            this(productId, productName, sku, unit, currentStock, lowStockThreshold, riskType,
                    forecastDemand, reason, confidence, dataSufficiency, null, null, "unknown",
                    null, BigDecimal.ZERO, null, List.of(), List.of(), null);
        }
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
            BigDecimal availableBudget,
            String marketArea) {
        public ProcurementRecommendationsRequest(Integer leadTimeDays,Integer horizonDays,BigDecimal availableBudget) {
            this(leadTimeDays,horizonDays,availableBudget,null);
        }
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
            @JsonAlias("model_or_rule") String modelOrRule,
            @JsonAlias("expected_cost") BigDecimal expectedCost,
            @JsonAlias("stock_coverage_days") BigDecimal stockCoverageDays,
            @JsonAlias("capi_objective_value") BigDecimal capiObjectiveValue,
            @JsonAlias("suggested_market") String suggestedMarket,
            @JsonAlias("market_area_fallback") Boolean marketAreaFallback,
            @JsonAlias("market_area_fallback_reason") String marketAreaFallbackReason,
            @JsonAlias("forecast_model") String forecastModel,
            @JsonAlias("forecast_validation_wape") BigDecimal forecastValidationWape,
            @JsonAlias("forecast_validation_bias") BigDecimal forecastValidationBias) {
        public ProcurementRecommendation(Long productId,String recommendationType,BigDecimal currentStock,
                BigDecimal forecastDemand,BigDecimal suggestedQuantity,String reason,String confidence,
                String dataSufficiency,String modelOrRule) {
            this(productId,recommendationType,currentStock,forecastDemand,suggestedQuantity,reason,confidence,
                    dataSufficiency,modelOrRule,null,null,null,null,null,null,null,null,null);
        }
    }

    public record ProcurementRecommendationsResponse(
            @JsonAlias("analyzed_at") String analyzedAt,
            List<ProcurementRecommendation> recommendations) {
    }
}
