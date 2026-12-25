package com.smartstock.entities;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.FetchType;
import jakarta.persistence.OneToOne;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "shops")
public class Shop {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 150)
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @NotBlank
    @Size(max = 255)
    @Column(name = "location", nullable = false, length = 255)
    private String location;

    @Column(name = "shop_category", nullable = false, length = 150)
    private String shopCategory = "";

    @Column(name = "phone_number", length = 16)
    private String phoneNumber;

    @Column(name = "email_address", length = 254)
    private String emailAddress;

    @Column(name = "full_address", length = 500)
    private String fullAddress;

    @Column(name = "city", length = 100)
    private String city;

    @Column(name = "state", length = 100)
    private String state;

    @Column(name = "pin_code", length = 6)
    private String pinCode;

    @Column(name = "market_area", length = 120)
    private String marketArea;

    @Column(nullable = false, length = 64)
    private String timezone = "Asia/Kolkata";

    @Column(precision = 10, scale = 7)
    private java.math.BigDecimal latitude;
    @Column(precision = 10, scale = 7)
    private java.math.BigDecimal longitude;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    @OneToOne(mappedBy = "shop", fetch = FetchType.LAZY)
    private ShopOwner owner;

    protected Shop() {
    }

    public Shop(String name, String location) {
        this.name = name;
        this.location = location;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getLocation() {
        return location;
    }

    public String getShopCategory() {
        return shopCategory;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public String getEmailAddress() { return emailAddress; }
    public String getFullAddress() { return fullAddress; }

    public String getCity() {
        return city;
    }

    public String getState() {
        return state;
    }

    public String getPinCode() {
        return pinCode;
    }

    public String getMarketArea() { return marketArea; }
    public String getTimezone() { return timezone == null || timezone.isBlank() ? "Asia/Kolkata" : timezone; }
    public java.math.BigDecimal getLatitude() { return latitude; }
    public java.math.BigDecimal getLongitude() { return longitude; }

    public void updateProfile(String name, String location, String category, String phone,
                              String city, String state, String pinCode) {
        if (!java.util.Objects.equals(this.location, location)) { this.latitude = null; this.longitude = null; }
        this.name = name;
        this.location = location;
        this.shopCategory = category;
        this.phoneNumber = phone;
        this.city = city;
        this.state = state;
        this.pinCode = pinCode;
    }

    public void setName(String name) { this.name = name; }
    public void setLocation(String location) {
        if (!java.util.Objects.equals(this.location, location)) { this.latitude = null; this.longitude = null; }
        this.location = location;
    }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public void setEmailAddress(String emailAddress) { this.emailAddress = emailAddress; }
    public void setShopCategory(String shopCategory) { this.shopCategory = shopCategory == null ? "" : shopCategory; }
    public void setFullAddress(String fullAddress) { this.fullAddress = fullAddress; }
    public void setCity(String city) { this.city = city; }
    public void setState(String state) { this.state = state; }
    public void setPinCode(String pinCode) { this.pinCode = pinCode; }

    public String geocodingQuery() {
        return String.join(", ", java.util.stream.Stream.of(location, city, state, pinCode)
                .filter(value -> value != null && !value.isBlank()).toList());
    }

    public void updateMarketProfile(String marketArea, String timezone) {
        this.marketArea = marketArea;
        this.timezone = timezone == null || timezone.isBlank() ? "Asia/Kolkata" : timezone;
    }

    public void setDetectedLocation(java.math.BigDecimal latitude, java.math.BigDecimal longitude, String marketArea) {
        this.latitude = latitude; this.longitude = longitude;
        if (marketArea != null && !marketArea.isBlank()) this.marketArea = marketArea;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
