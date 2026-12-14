package com.smartstock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "market_price_predictions")
public class MarketPricePrediction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(nullable = false, length = 150)
    private String commodity;

    @Column(name = "market_area", nullable = false, length = 120)
    private String marketArea;

    @Column(name = "market_name", length = 150)
    private String marketName;

    @Column(nullable = false, length = 32)
    private String unit;

    @Column(name = "predicted_direction", nullable = false, length = 20)
    private String predictedDirection;

    @Column(name = "predicted_change_percent", nullable = false, precision = 10, scale = 2)
    private BigDecimal predictedChangePercent;

    @Column(name = "baseline_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal baselinePrice;

    @Column(name = "predicted_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal predictedPrice;

    @Column(name = "estimated_days_to_increase")
    private Integer estimatedDaysToIncrease;

    @Column(name = "expected_increase_date")
    private LocalDate expectedIncreaseDate;

    @Column(name = "target_horizon_date", nullable = false)
    private LocalDate targetHorizonDate;

    @Column(nullable = false, length = 20)
    private String confidence;

    @Column(name = "freshness_hours")
    private Integer freshnessHours;

    @Column(name = "sources_summary", nullable = false, length = 255)
    private String sourcesSummary;

    @Column(name = "evidence_summary", nullable = false, length = 1000)
    private String evidenceSummary;

    @Column(name = "validation_status", nullable = false, length = 30)
    private String validationStatus = "PENDING";

    @Column(name = "actual_price", precision = 19, scale = 4)
    private BigDecimal actualPrice;

    @Column(name = "actual_change_percent", precision = 10, scale = 2)
    private BigDecimal actualChangePercent;

    @Column(name = "prediction_error_percent", precision = 10, scale = 2)
    private BigDecimal predictionErrorPercent;

    @Column(name = "direction_accurate")
    private Boolean directionAccurate;

    @Column(name = "validated_at", columnDefinition = "TIMESTAMP(6)")
    private Instant validatedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected MarketPricePrediction() {
    }

    public MarketPricePrediction(
            Shop shop,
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
            String evidenceSummary) {
        this.shop = shop;
        this.commodity = commodity;
        this.marketArea = marketArea;
        this.marketName = marketName;
        this.unit = unit;
        this.predictedDirection = predictedDirection;
        this.predictedChangePercent = predictedChangePercent;
        this.baselinePrice = baselinePrice;
        this.predictedPrice = predictedPrice;
        this.estimatedDaysToIncrease = estimatedDaysToIncrease;
        this.expectedIncreaseDate = expectedIncreaseDate;
        this.targetHorizonDate = targetHorizonDate;
        this.confidence = confidence;
        this.freshnessHours = freshnessHours;
        this.sourcesSummary = sourcesSummary;
        this.evidenceSummary = evidenceSummary;
        this.validationStatus = "PENDING";
    }

    public void validateOutcome(BigDecimal observedPrice, Instant validatedAt) {
        this.actualPrice = observedPrice;
        if (baselinePrice.signum() > 0) {
            this.actualChangePercent = observedPrice.subtract(baselinePrice)
                    .multiply(BigDecimal.valueOf(100))
                    .divide(baselinePrice, 2, RoundingMode.HALF_UP);
        } else {
            this.actualChangePercent = BigDecimal.ZERO;
        }
        if (observedPrice.signum() > 0) {
            this.predictionErrorPercent = predictedPrice.subtract(observedPrice).abs()
                    .multiply(BigDecimal.valueOf(100))
                    .divide(observedPrice, 2, RoundingMode.HALF_UP);
        } else {
            this.predictionErrorPercent = BigDecimal.ZERO;
        }
        boolean actualUp = actualChangePercent.compareTo(new BigDecimal("1.00")) >= 0;
        boolean actualDown = actualChangePercent.compareTo(new BigDecimal("-1.00")) <= 0;
        boolean match = switch (predictedDirection) {
            case "INCREASE" -> actualUp;
            case "DECREASE" -> actualDown;
            default -> !actualUp && !actualDown;
        };
        this.directionAccurate = match;
        this.validationStatus = match ? "VALIDATED_HIT" : "VALIDATED_MISS";
        this.validatedAt = validatedAt;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getCommodity() { return commodity; }
    public String getMarketArea() { return marketArea; }
    public String getMarketName() { return marketName; }
    public String getUnit() { return unit; }
    public String getPredictedDirection() { return predictedDirection; }
    public BigDecimal getPredictedChangePercent() { return predictedChangePercent; }
    public BigDecimal getBaselinePrice() { return baselinePrice; }
    public BigDecimal getPredictedPrice() { return predictedPrice; }
    public Integer getEstimatedDaysToIncrease() { return estimatedDaysToIncrease; }
    public LocalDate getExpectedIncreaseDate() { return expectedIncreaseDate; }
    public LocalDate getTargetHorizonDate() { return targetHorizonDate; }
    public String getConfidence() { return confidence; }
    public Integer getFreshnessHours() { return freshnessHours; }
    public String getSourcesSummary() { return sourcesSummary; }
    public String getEvidenceSummary() { return evidenceSummary; }
    public String getValidationStatus() { return validationStatus; }
    public BigDecimal getActualPrice() { return actualPrice; }
    public BigDecimal getActualChangePercent() { return actualChangePercent; }
    public BigDecimal getPredictionErrorPercent() { return predictionErrorPercent; }
    public Boolean getDirectionAccurate() { return directionAccurate; }
    public Instant getValidatedAt() { return validatedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
