package com.smartstock.entities;

import jakarta.persistence.Column;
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

@Entity
@Table(name = "supplier_product_quotes")
public class SupplierProductQuote {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "shop_id", nullable = false) private Shop shop;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({ @JoinColumn(name = "shop_id", referencedColumnName = "shop_id", insertable = false, updatable = false),
            @JoinColumn(name = "supplier_id", referencedColumnName = "id", nullable = false) }) private Supplier supplier;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumns({ @JoinColumn(name = "shop_id", referencedColumnName = "shop_id", insertable = false, updatable = false),
            @JoinColumn(name = "product_id", referencedColumnName = "id", nullable = false) }) private Product product;
    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4) private BigDecimal unitPrice;
    @Column(name = "available_quantity", nullable = false, precision = 19, scale = 4) private BigDecimal availableQuantity;
    @Column(name = "lead_time_days", nullable = false) private int leadTimeDays;
    @Column(name = "quote_date", nullable = false) private LocalDate quoteDate;
    @Column(name = "valid_until") private LocalDate validUntil;
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)") private Instant createdAt;

    protected SupplierProductQuote() { }

    public SupplierProductQuote(Shop shop, Supplier supplier, Product product, BigDecimal unitPrice,
            BigDecimal availableQuantity, int leadTimeDays, LocalDate quoteDate, LocalDate validUntil) {
        this.shop = shop; this.supplier = supplier; this.product = product; this.unitPrice = unitPrice;
        this.availableQuantity = availableQuantity; this.leadTimeDays = leadTimeDays;
        this.quoteDate = quoteDate; this.validUntil = validUntil; this.createdAt = Instant.now();
    }
    public Long getId() { return id; }
    public Shop getShop() { return shop; }
    public Supplier getSupplier() { return supplier; }
    public Product getProduct() { return product; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getAvailableQuantity() { return availableQuantity; }
    public int getLeadTimeDays() { return leadTimeDays; }
    public LocalDate getQuoteDate() { return quoteDate; }
    public LocalDate getValidUntil() { return validUntil; }
}
