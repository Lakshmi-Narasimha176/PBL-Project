package com.smartstock.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "shop_owners", uniqueConstraints = {
        @UniqueConstraint(name = "uq_shop_owners_email", columnNames = "email"),
        @UniqueConstraint(name = "uq_shop_owners_google_subject", columnNames = "google_subject"),
        @UniqueConstraint(name = "uq_shop_owners_shop_id", columnNames = "shop_id")
})
public class ShopOwner {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shop_id", nullable = false, unique = true)
    private Shop shop;

    @Column(name = "owner_name", nullable = false, length = 150)
    private String ownerName;

    @Column(name = "email", nullable = false, length = 254, unique = true)
    private String email;

    @Column(name = "google_subject", length = 255, unique = true)
    private String googleSubject;

    @JsonIgnore
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    protected ShopOwner() {
    }

    public ShopOwner(Shop shop, String ownerName, String email, String passwordHash) {
        this.shop = shop;
        this.ownerName = ownerName;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public Long getId() {
        return id;
    }

    public Shop getShop() {
        return shop;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public String getEmail() {
        return email;
    }

    public String getGoogleSubject() {
        return googleSubject;
    }

    public void linkGoogleSubject(String googleSubject) {
        this.googleSubject = googleSubject;
    }

    public void updateProfile(String ownerName, String email) {
        this.ownerName = ownerName;
        this.email = email;
    }

    @JsonIgnore
    public String getPasswordHash() {
        return passwordHash;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }
}
