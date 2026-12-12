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
import java.time.LocalDate;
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
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;
    @Column(name = "demand_uplift", nullable = false, precision = 8, scale = 4)
    private BigDecimal demandUplift;
    @Column(length = 1000)
    private String notes;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;
    @UpdateTimestamp @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected FestivalEvent() { }
    public FestivalEvent(Shop shop, String name, LocalDate startDate, LocalDate endDate, BigDecimal demandUplift, String notes) {
        this.shop = shop; update(name, startDate, endDate, demandUplift, notes);
    }
    public void update(String name, LocalDate startDate, LocalDate endDate, BigDecimal demandUplift, String notes) {
        if (endDate.isBefore(startDate)) throw new IllegalArgumentException("Event end date must be on or after its start date.");
        this.name = name; this.startDate = startDate; this.endDate = endDate;
        this.demandUplift = demandUplift; this.notes = notes;
    }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public String getName() { return name; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public BigDecimal getDemandUplift() { return demandUplift; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
