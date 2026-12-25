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
import java.time.Instant;

@Entity
@Table(name = "market_sync_logs")
public class MarketSyncLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @Column(name = "source_name", nullable = false, length = 100)
    private String sourceName;

    @Column(name = "sync_mode", nullable = false, length = 32)
    private String syncMode;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "records_imported", nullable = false)
    private int recordsImported;

    @Column(name = "markets_discovered", nullable = false)
    private int marketsDiscovered;

    @Column(name = "products_matched", nullable = false)
    private int productsMatched;

    @Column(name = "detail_message", length = 500)
    private String detailMessage;

    @Column(name = "synced_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant syncedAt;

    protected MarketSyncLog() {
    }

    public MarketSyncLog(
            Shop shop,
            String sourceName,
            String syncMode,
            String status,
            int recordsImported,
            int marketsDiscovered,
            int productsMatched,
            String detailMessage,
            Instant syncedAt) {
        this.shop = shop;
        this.sourceName = sourceName;
        this.syncMode = syncMode;
        this.status = status;
        this.recordsImported = recordsImported;
        this.marketsDiscovered = marketsDiscovered;
        this.productsMatched = productsMatched;
        this.detailMessage = detailMessage;
        this.syncedAt = syncedAt;
    }

    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getSourceName() { return sourceName; }
    public String getSyncMode() { return syncMode; }
    public String getStatus() { return status; }
    public int getRecordsImported() { return recordsImported; }
    public int getMarketsDiscovered() { return marketsDiscovered; }
    public int getProductsMatched() { return productsMatched; }
    public String getDetailMessage() { return detailMessage; }
    public Instant getSyncedAt() { return syncedAt; }
}
