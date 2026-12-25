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
import java.time.Instant;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "market_bulletins")
public class MarketBulletin {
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

    @Column(name = "bulletin_type", nullable = false, length = 40)
    private String bulletinType;

    @Column(nullable = false, length = 20)
    private String severity;

    @Column(name = "arrival_quantity", precision = 19, scale = 4)
    private BigDecimal arrivalQuantity;

    @Column(name = "arrival_change_percent", precision = 10, scale = 2)
    private BigDecimal arrivalChangePercent;

    @Column(nullable = false, length = 500)
    private String summary;

    @Column(nullable = false, length = 150)
    private String source;

    @Column(name = "published_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant publishedAt;

    @Column(name = "dedup_key", nullable = false, length = 200)
    private String dedupKey;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected MarketBulletin() {
    }

    public MarketBulletin(
            Shop shop,
            String commodity,
            String marketArea,
            String marketName,
            String bulletinType,
            String severity,
            BigDecimal arrivalQuantity,
            BigDecimal arrivalChangePercent,
            String summary,
            String source,
            Instant publishedAt,
            String dedupKey) {
        this.shop = shop;
        this.commodity = commodity;
        this.marketArea = marketArea;
        this.marketName = marketName;
        this.bulletinType = bulletinType;
        this.severity = severity;
        this.arrivalQuantity = arrivalQuantity;
        this.arrivalChangePercent = arrivalChangePercent;
        this.summary = summary;
        this.source = source;
        this.publishedAt = publishedAt;
        this.dedupKey = dedupKey;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getCommodity() { return commodity; }
    public String getMarketArea() { return marketArea; }
    public String getMarketName() { return marketName; }
    public String getBulletinType() { return bulletinType; }
    public String getSeverity() { return severity; }
    public BigDecimal getArrivalQuantity() { return arrivalQuantity; }
    public BigDecimal getArrivalChangePercent() { return arrivalChangePercent; }
    public String getSummary() { return summary; }
    public String getSource() { return source; }
    public Instant getPublishedAt() { return publishedAt; }
    public String getDedupKey() { return dedupKey; }
    public Instant getCreatedAt() { return createdAt; }
}
