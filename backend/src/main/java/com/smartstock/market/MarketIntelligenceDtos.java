package com.smartstock.market;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class MarketIntelligenceDtos {
    private MarketIntelligenceDtos() {
    }

    public record ProductCommodityMatchResponse(
            Long productId,
            String productName,
            String category,
            String currentCommodity,
            String suggestedCommodity,
            double score,
            String reason,
            boolean autoApplied) {
    }

    public record MarketBulletinRequest(
            @NotBlank @Size(max = 150) String commodity,
            @NotBlank @Size(max = 120) String marketArea,
            @Size(max = 150) String marketName,
            @NotBlank @Size(max = 40) String bulletinType,
            @Size(max = 20) String severity,
            BigDecimal arrivalQuantity,
            BigDecimal arrivalChangePercent,
            @NotBlank @Size(max = 500) String summary,
            @Size(max = 150) String source) {
    }

    public record MarketBulletinResponse(
            Long id,
            String commodity,
            String marketArea,
            String marketName,
            String bulletinType,
            String severity,
            BigDecimal arrivalQuantity,
            BigDecimal arrivalChangePercent,
            String summary,
            String source,
            Instant publishedAt) {
    }

    public record MarketPredictionRecordResponse(
            Long id,
            String commodity,
            String marketArea,
            String marketName,
            String unit,
            String predictedDirection,
            BigDecimal predictedChangePercent,
            BigDecimal baselinePrice,
            BigDecimal predictedPrice,
            Integer estimatedDaysToIncrease,
            LocalDate expectedIncreaseDate,
            LocalDate targetHorizonDate,
            String confidence,
            Integer freshnessHours,
            String sourcesSummary,
            String evidenceSummary,
            String validationStatus,
            BigDecimal actualPrice,
            BigDecimal actualChangePercent,
            BigDecimal predictionErrorPercent,
            Boolean directionAccurate,
            Instant validatedAt,
            Instant createdAt) {
    }

    public record PredictionValidationScorecard(
            int totalPredictions,
            int pendingCount,
            int validatedCount,
            int hitsCount,
            int missesCount,
            BigDecimal directionalAccuracyPercent,
            BigDecimal meanAbsErrorPercent) {
    }

    public record MarketSyncLogResponse(
            Long id,
            String sourceName,
            String syncMode,
            String status,
            int recordsImported,
            int marketsDiscovered,
            int productsMatched,
            String detailMessage,
            Instant syncedAt) {
    }

    public record MarketProviderStatusResponse(
            String provider, String status, boolean configured, Instant lastAttemptAt,
            Instant lastSuccessAt, Instant nextScheduledAttemptAt, LocalDate latestObservationDate,
            String lastDiagnostic) { }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UnusualMovementDto(
            String commodity,
            @JsonProperty("market_area") String marketArea,
            @JsonProperty("market_name") String marketName,
            @JsonProperty("price_date") LocalDate priceDate,
            @JsonProperty("observed_price") BigDecimal observedPrice,
            @JsonProperty("baseline_price") BigDecimal baselinePrice,
            @JsonProperty("percent_deviation") BigDecimal percentDeviation,
            @JsonProperty("z_score") BigDecimal zScore,
            String direction,
            String severity,
            String source,
            String reason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PricePredictionDto(
            String commodity,
            @JsonProperty("market_area") String marketArea,
            @JsonProperty("market_name") String marketName,
            String unit,
            @JsonProperty("current_price") BigDecimal currentPrice,
            @JsonProperty("predicted_price") BigDecimal predictedPrice,
            @JsonProperty("predicted_direction") String predictedDirection,
            @JsonProperty("predicted_change_percent") BigDecimal predictedChangePercent,
            @JsonProperty("estimated_days_to_increase") Integer estimatedDaysToIncrease,
            @JsonProperty("expected_increase_date") LocalDate expectedIncreaseDate,
            @JsonProperty("increase_window_summary") String increaseWindowSummary,
            String confidence,
            @JsonProperty("data_sufficiency") String dataSufficiency,
            @JsonProperty("freshness_hours") int freshnessHours,
            boolean stale,
            @JsonProperty("latest_price_date") LocalDate latestPriceDate,
            List<String> sources,
            List<String> evidence,
            @JsonProperty("backtest_directional_accuracy") BigDecimal backtestDirectionalAccuracy,
            @JsonProperty("backtest_mae_percent") BigDecimal backtestMaePercent,
            @JsonProperty("backtest_windows") int backtestWindows,
            @JsonProperty("accuracy_status") String accuracyStatus) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AiMarketIntelligenceResponse(
            @JsonProperty("analyzed_at") String analyzedAt,
            @JsonProperty("series_analyzed") int seriesAnalyzed,
            List<UnusualMovementDto> anomalies,
            List<PricePredictionDto> predictions) {
    }

    public record MarketIntelligenceOverviewResponse(
            boolean aiAnalysisAvailable,
            String aiNotice,
            int seriesAnalyzed,
            List<UnusualMovementDto> anomalies,
            List<PricePredictionDto> predictions,
            List<MarketPredictionRecordResponse> savedPredictions,
            PredictionValidationScorecard validationScorecard,
            List<MarketBulletinResponse> bulletins,
            List<MarketLocationResponse> discoveredMarkets,
            List<ProductCommodityMatchResponse> productMatches,
            List<MarketSyncLogResponse> syncLogs) {
    }

    public record MarketSyncSummaryResponse(
            int agmarknetImported,
            int cedaImported,
            int secondaryImported,
            int packagedImported,
            int packagedEnriched,
            int marketsDiscovered,
            int productsMatched,
            int predictionsValidated,
            List<String> providerNotes) {
    }

    public record ProductMarketPriceResponse(
            Long productId,
            String productName,
            String category,
            String unit,
            String mappedCommodity,
            String status,
            String localityMatch,
            String marketName,
            String marketArea,
            String state,
            String priceType,
            BigDecimal modalPrice,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            String sourceUnit,
            String currency,
            BigDecimal normalizedModalPrice,
            BigDecimal normalizedMinPrice,
            BigDecimal normalizedMaxPrice,
            String normalizedUnit,
            LocalDate observationDate,
            String source,
            Instant sourceTimestamp,
            boolean stale) {
    }

    public record IntradaySupplierQuotePoint(
            Long supplierId,
            String supplierName,
            BigDecimal unitPrice,
            String unit,
            String currency,
            Integer leadTimeDays,
            LocalDate quoteDate,
            LocalDate validUntil,
            boolean stale,
            String freshnessStatus) {
    }

    public record IntradayMarketObservationPoint(
            String marketName,
            String marketArea,
            String state,
            BigDecimal price,
            BigDecimal normalizedPrice,
            String unit,
            String normalizedUnit,
            String currency,
            LocalDate observationDate,
            Instant retrievedAt,
            String source,
            String verificationStatus,
            String freshnessStatus) {
    }

    public record IntradayPriceComparisonResponse(
            Long productId,
            String productName,
            String unit,
            String mappedCommodity,
            String freshnessStatus,
            BigDecimal lowestVerifiedPrice,
            BigDecimal highestVerifiedPrice,
            BigDecimal potentialSavingsPerUnit,
            BigDecimal priceChangePercent,
            List<IntradaySupplierQuotePoint> supplierQuotes,
            List<IntradayMarketObservationPoint> marketObservations) {
    }
}
