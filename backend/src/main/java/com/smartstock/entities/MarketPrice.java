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

@Entity
@Table(name = "market_prices")
public class MarketPrice {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "shop_id", nullable = false) private Shop shop;
    @Column(nullable = false, length = 150) private String commodity;
    @Column(name = "market_area", nullable = false, length = 120) private String marketArea;
    @Column(name = "market_name", nullable = false, length = 150) private String marketName;
    @Column(nullable = false, precision = 19, scale = 4) private BigDecimal price;
    @Column(name = "min_price", precision = 19, scale = 4) private BigDecimal minPrice;
    @Column(name = "max_price", precision = 19, scale = 4) private BigDecimal maxPrice;
    @Column(name = "arrival_quantity", precision = 19, scale = 4) private BigDecimal arrivalQuantity;
    @Column(name = "arrival_unit", length = 32) private String arrivalUnit;
    @Column(name = "product_type", nullable = false, length = 32) private String productType = "COMMODITY";
    @Column(length = 120) private String brand;
    @Column(name = "pack_size", length = 64) private String packSize;
    @Column(nullable = false, length = 32) private String unit;
    @Column(name = "price_date", nullable = false) private LocalDate priceDate;
    @Column(nullable = false, length = 150) private String source;
    @Column(name = "source_timestamp", nullable = false, columnDefinition = "TIMESTAMP(6)") private Instant sourceTimestamp;
    @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)") private Instant createdAt;
    protected MarketPrice() { }
    public MarketPrice(Shop shop, String commodity, String marketArea, String marketName, BigDecimal price,
            String unit, LocalDate priceDate, String source, Instant sourceTimestamp) {
        this.shop=shop; this.commodity=commodity; this.marketArea=marketArea; this.marketName=marketName;
        this.price=price; this.unit=unit; this.priceDate=priceDate; this.source=source; this.sourceTimestamp=sourceTimestamp;
        this.productType = "COMMODITY";
    }
    public void enrichDetails(BigDecimal minPrice, BigDecimal maxPrice, BigDecimal arrivalQuantity,
            String arrivalUnit, String productType, String brand, String packSize) {
        this.minPrice = minPrice;
        this.maxPrice = maxPrice;
        this.arrivalQuantity = arrivalQuantity;
        this.arrivalUnit = arrivalUnit;
        this.productType = (productType == null || productType.isBlank()) ? "COMMODITY" : productType;
        this.brand = brand;
        this.packSize = packSize;
    }
    public Long getId(){return id;} public Shop getShop(){return shop;} public String getCommodity(){return commodity;}
    public String getMarketArea(){return marketArea;} public String getMarketName(){return marketName;} public BigDecimal getPrice(){return price;}
    public BigDecimal getMinPrice(){return minPrice;} public BigDecimal getMaxPrice(){return maxPrice;}
    public BigDecimal getArrivalQuantity(){return arrivalQuantity;} public String getArrivalUnit(){return arrivalUnit;}
    public String getProductType(){return productType;} public String getBrand(){return brand;} public String getPackSize(){return packSize;}
    public String getUnit(){return unit;} public LocalDate getPriceDate(){return priceDate;} public String getSource(){return source;}
    public Instant getSourceTimestamp(){return sourceTimestamp;} public Instant getCreatedAt(){return createdAt;}
}
