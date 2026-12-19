package com.smartstock.ai;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.DecimalMin;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;

public final class AiDtos {
    private AiDtos() {
    }

    public record StatusResponse(
            String status,
            @JsonProperty("supported_capabilities")
            List<String> supportedCapabilities) {
    }

    public record ProductContext(
            Long productId,
            String productName,
            String sku,
            String unit,
            BigDecimal currentStock,
            @JsonProperty("on_order_quantity")
            BigDecimal onOrderQuantity,
            BigDecimal lowStockThreshold,
            BigDecimal purchasePrice,
            Integer leadTimeDays,
            BigDecimal budget) {
    }

    public record DemandObservation(
            String date,
            BigDecimal quantity) {
    }

    public record InventoryInsightsRequest(
            List<ProductContext> products) {
    }

    public record InventoryRisk(
            @JsonProperty("product_id")
            Long productId,
            @JsonProperty("product_name")
            String productName,
            String sku,
            String unit,
            @JsonProperty("current_stock")
            BigDecimal currentStock,
            @JsonProperty("low_stock_threshold")
            BigDecimal lowStockThreshold,
            @JsonProperty("risk_type")
            String riskType,
            @JsonProperty("stock_coverage_days")
            BigDecimal stockCoverageDays,
            @JsonProperty("forecast_demand")
            BigDecimal forecastDemand,
            String reason,
            String confidence,
            @JsonProperty("data_sufficiency") String dataSufficiency,
            @JsonProperty("predicted_stockout_date") LocalDate predictedStockoutDate,
            @JsonProperty("movement_status") String movementStatus,
            @JsonProperty("excess_quantity") BigDecimal excessQuantity,
            @JsonProperty("expiry_risk_quantity") BigDecimal expiryRiskQuantity,
            @JsonProperty("estimated_wastage_cost") BigDecimal estimatedWastageCost,
            @JsonProperty("expiry_risks") List<Map<String, Object>> expiryRisks,
            @JsonProperty("actionable_alerts") List<String> actionableAlerts,
            @JsonProperty("capi_risk_cost") BigDecimal capiRiskCost) {
        public InventoryRisk(Long productId, String productName, String sku, String unit,
                BigDecimal currentStock, BigDecimal lowStockThreshold, String riskType,
                BigDecimal stockCoverageDays, BigDecimal forecastDemand, String reason,
                String confidence, String dataSufficiency) {
            this(productId, productName, sku, unit, currentStock, lowStockThreshold, riskType,
                    stockCoverageDays, forecastDemand, reason, confidence, dataSufficiency,
                    null, "unknown", null, BigDecimal.ZERO, null, List.of(), List.of(), null);
        }
    }

    public record InventoryInsightsResponse(
            @JsonProperty("analyzed_at")
            String analyzedAt,
            @JsonProperty("product_count")
            int productCount,
            @JsonProperty("low_stock_count")
            int lowStockCount,
            @JsonProperty("out_of_stock_count")
            int outOfStockCount,
            List<InventoryRisk> risks) {
    }

    public record DemandForecastRequest(
            @NotNull @Positive
            Long productId,
            @Min(1) @Max(365)
            Integer horizonDays) {
    }

    public record DemandForecastResponse(
            @JsonProperty("product_id")
            Long productId,
            @JsonProperty("forecast_horizon_days")
            int forecastHorizonDays,
            @JsonProperty("predicted_daily_quantities")
            List<BigDecimal> predictedDailyQuantities,
            @JsonProperty("predicted_total_quantity")
            BigDecimal predictedTotalQuantity,
            String uncertainty,
            String confidence,
            @JsonProperty("data_sufficiency")
            String dataSufficiency,
            @JsonProperty("model_or_rule")
            String modelOrRule,
            @JsonProperty("evaluation_metrics")
            Map<String, BigDecimal> evaluationMetrics,
            @JsonProperty("accuracy_status")
            String accuracyStatus,
            String reason) {
    }

    public record ProcurementRecommendationsRequest(
            @Min(1) @Max(365)
            Integer leadTimeDays,
            @Min(1) @Max(365)
            Integer horizonDays,
            @DecimalMin("0")
            BigDecimal availableBudget,
            String marketArea) {
        public ProcurementRecommendationsRequest(Integer leadTimeDays, Integer horizonDays, BigDecimal availableBudget) {
            this(leadTimeDays, horizonDays, availableBudget, null);
        }
    }

    public record NewsSignal(String headline, String url, String source,
            @JsonProperty("published_at") String publishedAt,
            @JsonProperty("retrieved_at") String retrievedAt, String category, String region,
            @JsonProperty("relevance_score") BigDecimal relevanceScore,
            @JsonProperty("local_match") Boolean localMatch) {}

    public record ProcurementOpportunity(String status, String confidence,
            @JsonProperty("reported_regions") List<String> reportedRegions,
            @JsonProperty("producing_regions") List<String> producingRegions,
            @JsonProperty("local_observed_change_percent") BigDecimal localObservedChangePercent,
            @JsonProperty("estimated_transmission_days") Integer estimatedTransmissionDays,
            @JsonProperty("stock_coverage_days") BigDecimal stockCoverageDays,
            @JsonProperty("supplier_lead_days") Integer supplierLeadDays,
            List<String> evidence, List<String> limitations) {}

    public record ProcurementRecommendation(
            @JsonProperty("product_id")
            Long productId,
            @JsonProperty("recommendation_type")
            String recommendationType,
            @JsonProperty("current_stock")
            BigDecimal currentStock,
            @JsonProperty("forecast_demand")
            BigDecimal forecastDemand,
            @JsonProperty("suggested_quantity")
            BigDecimal suggestedQuantity,
            String reason,
            String confidence,
            @JsonProperty("data_sufficiency")
            String dataSufficiency,
            @JsonProperty("model_or_rule")
            String modelOrRule,
            @JsonProperty("expected_cost") BigDecimal expectedCost,
            @JsonProperty("stock_coverage_days") BigDecimal stockCoverageDays,
            @JsonProperty("capi_objective_value") BigDecimal capiObjectiveValue,
            @JsonProperty("suggested_market") String suggestedMarket,
            @JsonProperty("market_area_fallback") Boolean marketAreaFallback,
            @JsonProperty("market_area_fallback_reason") String marketAreaFallbackReason,
            @JsonProperty("suggested_supplier_id") Long suggestedSupplierId,
            @JsonProperty("suggested_supplier") String suggestedSupplier,
            @JsonProperty("supplier_quote_price") BigDecimal supplierQuotePrice,
            @JsonProperty("supplier_lead_time_days") Integer supplierLeadTimeDays,
            @JsonProperty("supplier_quote_valid_until") LocalDate supplierQuoteValidUntil,
            @JsonProperty("supplier_reliability_score") BigDecimal supplierReliabilityScore,
            @JsonProperty("supplier_reliability_sample_size") Integer supplierReliabilitySampleSize,
            @JsonProperty("forecast_model") String forecastModel,
            @JsonProperty("forecast_validation_wape") BigDecimal forecastValidationWape,
            @JsonProperty("forecast_validation_bias") BigDecimal forecastValidationBias,
            @JsonProperty("market_price_forecast") BigDecimal marketPriceForecast,
            @JsonProperty("market_price_change_percent") BigDecimal marketPriceChangePercent,
            @JsonProperty("market_price_forecast_confidence") String marketPriceForecastConfidence,
            @JsonProperty("market_price_timing") String marketPriceTiming,
            @JsonProperty("supplier_average_actual_delivery_days") BigDecimal supplierAverageActualDeliveryDays,
            @JsonProperty("supplier_delivery_duration_sample_size") Integer supplierDeliveryDurationSampleSize,
            @JsonProperty("news_signals") List<NewsSignal> newsSignals,
            ProcurementOpportunity opportunity) {
        public ProcurementRecommendation(Long productId, String recommendationType, BigDecimal currentStock,
                BigDecimal forecastDemand, BigDecimal suggestedQuantity, String reason, String confidence,
                String dataSufficiency, String modelOrRule) {
            this(productId, recommendationType, currentStock, forecastDemand, suggestedQuantity, reason,
                    confidence, dataSufficiency, modelOrRule, null, null, null, null, null, null, null, null, null, null,
                    null, null, null, null, null, null, null, null, null, null, null, null, List.of(), null);
        }
    }

    public record ProcurementRecommendationsResponse(
            @JsonProperty("analyzed_at")
            String analyzedAt,
            List<ProcurementRecommendation> recommendations) {
    }
}
