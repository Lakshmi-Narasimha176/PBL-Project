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
    @Column(name = "regional_name", length = 150) private String regionalName;
    @Column(name = "source_revision", length = 80) private String sourceRevision;
    @Column(name = "source_start_date") private LocalDate sourceStartDate;
    @Column(name = "source_end_date") private LocalDate sourceEndDate;
    @Column(name = "date_status", nullable = false, length = 32) private String dateStatus = "OWNER_ENTERED";
    @Column(name = "date_confidence", nullable = false, length = 12) private String dateConfidence = "UNRATED";
    @Column(name = "date_tentative", nullable = false) private boolean dateTentative;
    @Column(name = "date_scope", nullable = false, length = 24) private String dateScope = "SHOP_LOCAL";
    @Column(name = "calendar_date_notes", length = 1000) private String calendarDateNotes;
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
        if (sourceName != null) {
            dateStatus = "OWNER_OVERRIDE";
            dateConfidence = "HIGH";
        }
    }
    public void updateImported(String eventName, String state, LocalDate startDate, LocalDate endDate,
            String sourceName, String sourceKey) {
        applyImported(eventName, null, state, startDate, endDate, sourceName, sourceKey,
                "unknown", false, state == null ? "NATIONAL" : "STATE_UT", null);
    }
    public void applyImported(String eventName, String regionalName, String state, LocalDate startDate, LocalDate endDate,
            String sourceName, String sourceKey, String sourceRevision, boolean tentative, String scope, String notes) {
        applyImported(eventName, regionalName, state, startDate, endDate, sourceName, sourceKey,
                sourceRevision, tentative, scope, notes, tentative ? "LOW" : "MEDIUM");
    }

    public void applyImported(String eventName, String regionalName, String state, LocalDate startDate, LocalDate endDate,
            String sourceName, String sourceKey, String sourceRevision, boolean tentative, String scope, String notes,
            String confidence) {
        this.sourceStartDate = startDate;
        this.sourceEndDate = endDate;
        boolean ownerResolved = "OWNER_OVERRIDE".equals(dateStatus) || "CONFLICTING_SOURCE".equals(dateStatus);
        boolean conflict = ownerResolved && (!this.startDate.equals(startDate) || !this.endDate.equals(endDate));
        update(eventName, ownerResolved ? this.startDate : startDate, ownerResolved ? this.endDate : endDate,
                demandUplift == null ? BigDecimal.ZERO : demandUplift, this.notes);
        this.state = state;
        this.city = null;
        this.sourceName = sourceName;
        this.sourceKey = sourceKey;
        this.regionalName = regionalName;
        this.sourceRevision = sourceRevision;
        this.dateTentative = tentative;
        this.dateScope = scope;
        this.dateConfidence = Set.of("HIGH", "MEDIUM", "LOW").contains(confidence) ? confidence : "MEDIUM";
        if (conflict) this.dateConfidence = "LOW";
        else if (ownerResolved) this.dateConfidence = "HIGH";
        this.calendarDateNotes = conflict
                ? "Provider date differs from the owner-resolved date; original provider dates are retained. " + safeNote(notes)
                : notes;
        this.dateStatus = conflict ? "CONFLICTING_SOURCE" : tentative ? "TENTATIVE" : ownerResolved ? "OWNER_OVERRIDE" : "PROVIDER_CANDIDATE";
    }
    public void setCalendarSource(String sourceName, String sourceKey) {
        this.sourceName = sourceName;
        this.sourceKey = sourceKey;
    }
    public void markOwnerDateOverride() {
        if (sourceName != null) {
            dateStatus = "OWNER_OVERRIDE";
            dateConfidence = "HIGH";
        }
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
    public String getRegionalName() { return regionalName; }
    public String getSourceRevision() { return sourceRevision; }
    public LocalDate getSourceStartDate() { return sourceStartDate; }
    public LocalDate getSourceEndDate() { return sourceEndDate; }
    public String getDateStatus() { return dateStatus; }
    public String getDateConfidence() { return dateConfidence; }
    public boolean isDateTentative() { return dateTentative; }
    public String getDateScope() { return dateScope; }
    public String getCalendarDateNotes() { return calendarDateNotes; }
    private static String safeNote(String note) { return note == null ? "" : note; }
    public Set<Long> getProductIds() { return Set.copyOf(productIds); }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
