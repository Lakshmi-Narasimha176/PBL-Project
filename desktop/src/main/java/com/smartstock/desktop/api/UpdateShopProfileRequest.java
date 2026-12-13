package com.smartstock.desktop.api;

public record UpdateShopProfileRequest(
        String shopName,
        String ownerName,
        String phoneNumber,
        String emailAddress,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode,
        String marketArea,
        String timezone) {

    public UpdateShopProfileRequest(String shopName, String ownerName, String phoneNumber, String emailAddress,
            String shopCategory, String fullAddress, String city, String state, String pinCode) {
        this(shopName, ownerName, phoneNumber, emailAddress, shopCategory, fullAddress, city, state, pinCode, "",
                "Asia/Kolkata");
    }
}
