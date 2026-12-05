package com.smartstock.desktop.settings.model;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import java.util.Objects;

public final class ShopProfile {
    private final StringProperty shopName = new SimpleStringProperty(this, "shopName", "");
    private final StringProperty ownerName = new SimpleStringProperty(this, "ownerName", "");
    private final StringProperty phoneNumber = new SimpleStringProperty(this, "phoneNumber", "");
    private final StringProperty emailAddress = new SimpleStringProperty(this, "emailAddress", "");
    private final StringProperty shopCategory = new SimpleStringProperty(this, "shopCategory", "");
    private final StringProperty fullAddress = new SimpleStringProperty(this, "fullAddress", "");
    private final StringProperty city = new SimpleStringProperty(this, "city", "");
    private final StringProperty state = new SimpleStringProperty(this, "state", "");
    private final StringProperty pinCode = new SimpleStringProperty(this, "pinCode", "");

    public ShopProfile(String shopName, String ownerName, String phoneNumber, String emailAddress,
                       String shopCategory, String fullAddress, String city, String state, String pinCode) {
        this.shopName.set(Objects.requireNonNull(shopName));
        this.ownerName.set(Objects.requireNonNull(ownerName));
        this.phoneNumber.set(Objects.requireNonNull(phoneNumber));
        this.emailAddress.set(Objects.requireNonNull(emailAddress));
        this.shopCategory.set(Objects.requireNonNull(shopCategory));
        this.fullAddress.set(Objects.requireNonNull(fullAddress));
        this.city.set(Objects.requireNonNull(city));
        this.state.set(Objects.requireNonNull(state));
        this.pinCode.set(Objects.requireNonNull(pinCode));
    }

    public StringProperty shopNameProperty() {
        return shopName;
    }

    public String getShopName() {
        return shopName.get();
    }

    public StringProperty ownerNameProperty() {
        return ownerName;
    }

    public String getOwnerName() {
        return ownerName.get();
    }

    public StringProperty phoneNumberProperty() {
        return phoneNumber;
    }

    public String getPhoneNumber() {
        return phoneNumber.get();
    }

    public StringProperty emailAddressProperty() {
        return emailAddress;
    }

    public String getEmailAddress() {
        return emailAddress.get();
    }

    public StringProperty shopCategoryProperty() {
        return shopCategory;
    }

    public String getShopCategory() {
        return shopCategory.get();
    }

    public StringProperty fullAddressProperty() {
        return fullAddress;
    }

    public String getFullAddress() {
        return fullAddress.get();
    }

    public StringProperty cityProperty() {
        return city;
    }

    public String getCity() {
        return city.get();
    }

    public StringProperty stateProperty() {
        return state;
    }

    public String getState() {
        return state.get();
    }

    public StringProperty pinCodeProperty() {
        return pinCode;
    }

    public String getPinCode() {
        return pinCode.get();
    }

    public ShopProfile copy() {
        return new ShopProfile(getShopName(), getOwnerName(), getPhoneNumber(), getEmailAddress(),
                getShopCategory(), getFullAddress(), getCity(), getState(), getPinCode());
    }
}
