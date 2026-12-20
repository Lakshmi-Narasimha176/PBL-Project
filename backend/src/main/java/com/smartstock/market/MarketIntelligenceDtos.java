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
    public record AiMarketIntelligenceResponse(
            @JsonProperty("analyzed_at") String analyzedAt,
            @JsonProperty("series_analyzed") int seriesAnalyzed,
            List<UnusualMovementDto> anomalies) {
    }

    public record MarketIntelligenceOverviewResponse(
            boolean aiAnalysisAvailable,
            String aiNotice,
            int seriesAnalyzed,
            List<UnusualMovementDto> anomalies,
            List<MarketBulletinResponse> bulletins,
            List<MarketLocationResponse> discoveredMarkets,
            List<ProductCommodityMatchResponse> productMatches,
            List<MarketSyncLogResponse> syncLogs) {
    }

    public record MarketSyncSummaryResponse(
            int agmarknetImported,
            int secondaryImported,
            int packagedImported,
            int packagedEnriched,
            int marketsDiscovered,
            int productsMatched,
            List<String> providerNotes) {
    }
}
