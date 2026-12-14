package com.smartstock.entities;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinColumns;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.Set;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "festival_events")
public class FestivalEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;
    @Column(nullable = false, length = 150)
    private String name;
    @Column(length = 100)
    private String state;
    @Column(length = 100)
    private String city;
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;
    @Column(name = "demand_uplift", nullable = false, precision = 8, scale = 4)
    private BigDecimal demandUplift;
    @Column(length = 1000)
    private String notes;
    @Column(name = "source_name", length = 80)
    private String sourceName;
    @Column(name = "source_key", length = 200)
    private String sourceKey;
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "festival_event_products", joinColumns = {
            @JoinColumn(name = "festival_event_id", referencedColumnName = "id"),
            @JoinColumn(name = "shop_id", referencedColumnName = "shop_id")
    })
    @Column(name = "product_id", nullable = false)
    private Set<Long> productIds = new LinkedHashSet<>();
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected FestivalEvent() { }
    public FestivalEvent(Shop shop, String name, LocalDate startDate, LocalDate endDate, BigDecimal demandUplift, String notes) {
        this.shop = shop; update(name, startDate, endDate, demandUplift, notes);
    }
    public FestivalEvent(Shop shop, String eventName, String state, String city,
            LocalDate startDate, LocalDate endDate, Set<Long> productIds) {
        this(shop, eventName, startDate, endDate, BigDecimal.ZERO, null);
        update(eventName, state, city, startDate, endDate, productIds);
    }
    public void update(String name, LocalDate startDate, LocalDate endDate, BigDecimal demandUplift, String notes) {
        if (endDate.isBefore(startDate)) throw new IllegalArgumentException("Event end date must be on or after its start date.");
        this.name = name; this.startDate = startDate; this.endDate = endDate;
        this.demandUplift = demandUplift; this.notes = notes;
    }
    public void update(String eventName, String state, String city,
            LocalDate startDate, LocalDate endDate, Set<Long> productIds) {
        update(eventName, startDate, endDate, demandUplift == null ? BigDecimal.ZERO : demandUplift, notes);
        this.state = state;
        this.city = city;
        this.productIds.clear();
        this.productIds.addAll(productIds);
    }
    public void updateImported(String eventName, String state, LocalDate startDate, LocalDate endDate,
            String sourceName, String sourceKey) {
        update(eventName, startDate, endDate, demandUplift == null ? BigDecimal.ZERO : demandUplift, notes);
        this.state = state;
        this.city = null;
        this.sourceName = sourceName;
        this.sourceKey = sourceKey;
    }
    public void setCalendarSource(String sourceName, String sourceKey) {
        this.sourceName = sourceName;
        this.sourceKey = sourceKey;
    }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getName() { return name; }
    public String getEventName() { return name; }
    public String getState() { return state; }
    public String getCity() { return city; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public BigDecimal getDemandUplift() { return demandUplift; }
    public String getNotes() { return notes; }
    public String getSourceName() { return sourceName; }
    public String getSourceKey() { return sourceKey; }
    public Set<Long> getProductIds() { return Set.copyOf(productIds); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
