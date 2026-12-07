package com.smartstock.desktop.api;

import java.time.Instant;

public record SupplierInfo(Long id, String name, String contactPerson, String phoneNumber, String emailAddress,
        String fullAddress, String city, String state, String pinCode, String productsSupplied,
        String paymentTerms, String additionalNotes, boolean active, Instant createdAt) { }
