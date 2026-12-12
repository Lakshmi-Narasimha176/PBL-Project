package com.smartstock.settings;

public record ShopProfileResponse(
        Long ownerId,
        String ownerName,
        String emailAddress,
        Long shopId,
        String shopName,
        String phoneNumber,
        String shopCategory,
        String fullAddress,
        String city,
        String state,
        String pinCode,
        String marketArea,
        String timezone,
        java.math.BigDecimal latitude,
        java.math.BigDecimal longitude) {
    public ShopProfileResponse(Long ownerId, String ownerName, String emailAddress, Long shopId, String shopName,
            String phoneNumber, String shopCategory, String fullAddress, String city, String state, String pinCode) {
        this(ownerId, ownerName, emailAddress, shopId, shopName, phoneNumber, shopCategory, fullAddress, city, state, pinCode, null, "Asia/Kolkata", null, null);
    }
}
