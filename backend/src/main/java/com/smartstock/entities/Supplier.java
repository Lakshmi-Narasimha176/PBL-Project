package com.smartstock.entities;

import java.time.Instant;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Entity
@Table(name = "suppliers")
public class Supplier {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false)
    private Shop shop;

    @NotBlank
    @Size(max = 150)
    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Size(max = 150)
    @Column(name = "contact_person", length = 150)
    private String contactPerson;
    @Size(max = 32)
    @Column(name = "phone_number", length = 32)
    private String phoneNumber;
    @Size(max = 255)
    @Column(name = "email_address", length = 255)
    private String emailAddress;
    @Size(max = 255)
    @Column(name = "full_address", length = 255)
    private String fullAddress;
    @Size(max = 100)
    @Column(name = "city", length = 100)
    private String city;
    @Size(max = 100)
    @Column(name = "state", length = 100)
    private String state;
    @Size(max = 20)
    @Column(name = "pin_code", length = 20)
    private String pinCode;
    @Size(max = 255)
    @Column(name = "products_supplied", length = 255)
    private String productsSupplied;
    @Size(max = 255)
    @Column(name = "payment_terms", length = 255)
    private String paymentTerms;
    @Size(max = 1000)
    @Column(name = "additional_notes", length = 1000)
    private String additionalNotes;
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false, columnDefinition = "TIMESTAMP(6)")
    private Instant updatedAt;

    protected Supplier() {
    }

    public Supplier(Shop shop, String name) {
        this.shop = shop;
        this.name = name;
    }

    public void update(String name, String contactPerson, String phoneNumber, String emailAddress,
            String fullAddress, String city, String state, String pinCode, String productsSupplied,
            String paymentTerms, String additionalNotes) {
        this.name = name;
        this.contactPerson = contactPerson;
        this.phoneNumber = phoneNumber;
        this.emailAddress = emailAddress;
        this.fullAddress = fullAddress;
        this.city = city;
        this.state = state;
        this.pinCode = pinCode;
        this.productsSupplied = productsSupplied;
        this.paymentTerms = paymentTerms;
        this.additionalNotes = additionalNotes;
    }

    public void setActive(boolean active) { this.active = active; }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public String getName() { return name; }
    public String getContactPerson() { return contactPerson; }
    public String getPhoneNumber() { return phoneNumber; }
    public String getEmailAddress() { return emailAddress; }
    public String getFullAddress() { return fullAddress; }
    public String getCity() { return city; }
    public String getState() { return state; }
    public String getPinCode() { return pinCode; }
    public String getProductsSupplied() { return productsSupplied; }
    public String getPaymentTerms() { return paymentTerms; }
    public String getAdditionalNotes() { return additionalNotes; }
    public boolean isActive() { return active; }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
