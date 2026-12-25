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
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "notifications")
public class ShopNotification {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @Column(name = "notification_type", nullable = false, length = 40)
    private String type;
    @Column(nullable = false, length = 180)
    private String title;
    @Column(nullable = false, length = 1200)
    private String message;
    @Column(nullable = false, length = 16)
    private String severity;
    @Column(name = "related_entity_type", length = 32)
    private String relatedEntityType;
    @Column(name = "related_entity_id")
    private Long relatedEntityId;
    @Column(name = "deduplication_key", length = 150)
    private String deduplicationKey;
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;
    @Column(name = "read_at", columnDefinition = "TIMESTAMP(6)")
    private Instant readAt;
    @Column(name = "resolved_at", columnDefinition = "TIMESTAMP(6)")
    private Instant resolvedAt;

    protected ShopNotification() { }
    public ShopNotification(Shop shop, String type, String title, String message, String severity,
            String relatedEntityType, Long relatedEntityId, String deduplicationKey) {
        this.shop = shop; this.type = type; this.title = title; this.message = message; this.severity = severity;
        this.relatedEntityType = relatedEntityType; this.relatedEntityId = relatedEntityId;
        this.deduplicationKey = deduplicationKey;
    }
    public void markRead(Instant at) { if (readAt == null) readAt = at; }
    public void resolve(Instant at) { if (resolvedAt == null) resolvedAt = at; deduplicationKey = null; }
    public void refresh(String title, String message, String severity) {
        boolean changed = !java.util.Objects.equals(this.title, title)
                || !java.util.Objects.equals(this.message, message)
                || !java.util.Objects.equals(this.severity, severity);
        this.title = title;
        this.message = message;
        this.severity = severity;
        if (changed) this.readAt = null;
    }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getType() { return type; }
    public String getTitle() { return title; }
    public String getMessage() { return message; }
    public String getSeverity() { return severity; }
    public String getRelatedEntityType() { return relatedEntityType; }
    public Long getRelatedEntityId() { return relatedEntityId; }
    public String getDeduplicationKey() { return deduplicationKey; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReadAt() { return readAt; }
    public Instant getResolvedAt() { return resolvedAt; }
}
