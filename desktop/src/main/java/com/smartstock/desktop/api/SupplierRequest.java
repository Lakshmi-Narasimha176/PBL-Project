package com.smartstock.desktop.api;

public record SupplierRequest(String name, String contactPerson, String phoneNumber, String emailAddress,
        String fullAddress, String city, String state, String pinCode, String productsSupplied,
        String paymentTerms, String additionalNotes) { }
