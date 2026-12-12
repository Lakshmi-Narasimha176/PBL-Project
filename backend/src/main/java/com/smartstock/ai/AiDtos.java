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
            @JsonProperty("data_sufficiency")
            String dataSufficiency) {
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
            BigDecimal availableBudget) {
    }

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
            String modelOrRule) {
    }

    public record ProcurementRecommendationsResponse(
            @JsonProperty("analyzed_at")
            String analyzedAt,
            List<ProcurementRecommendation> recommendations) {
    }
}
