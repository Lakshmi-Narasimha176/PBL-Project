package com.smartstock.entities;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "notifications")
public class ShopNotification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @Column(nullable = false, length = 32) private String type;
    @Column(nullable = false, length = 200) private String title;
    @Column(nullable = false, length = 1000) private String message;
    @Column(nullable = false, length = 16) private String severity;
    @Column(name = "related_entity_type", length = 32) private String relatedEntityType;
    @Column(name = "related_entity_id") private Long relatedEntityId;
    @Column(name = "deduplication_key", length = 200) private String deduplicationKey;
    @Column(name = "read_at", columnDefinition = "TIMESTAMP(6)") private Instant readAt;
    @Column(name = "resolved_at", columnDefinition = "TIMESTAMP(6)") private Instant resolvedAt;
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    protected ShopNotification() {}
    public ShopNotification(Shop shop, String type, String title, String message, String severity,
            String relatedEntityType, Long relatedEntityId, String deduplicationKey) {
        this.shop = shop; this.type = type; this.title = title; this.message = message;
        this.severity = severity; this.relatedEntityType = relatedEntityType;
        this.relatedEntityId = relatedEntityId; this.deduplicationKey = deduplicationKey;
        this.createdAt = Instant.now();
    }
    public void markRead(Instant at) { readAt = at; }
    public void resolve(Instant at) { resolvedAt = at; }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getSeverity() { return severity; }
    public String getRelatedEntityType() { return relatedEntityType; }
    public Long getRelatedEntityId() { return relatedEntityId; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getResolvedAt() { return resolvedAt; }
}
