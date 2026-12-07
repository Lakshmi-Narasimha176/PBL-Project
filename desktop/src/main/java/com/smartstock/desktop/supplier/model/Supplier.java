package com.smartstock.desktop.supplier.model;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record Supplier(
        String id,
        String companyName,
        String contactPerson,
        String phoneNumber,
        String emailAddress,
        String fullAddress,
        String city,
        String state,
        String pinCode,
        String productsSupplied,
        String paymentTerms,
        String additionalNotes,
        SupplierStatus status,
        LocalDate addedDate,
        List<PurchaseRecord> purchaseHistory) {

    public Supplier {
        Objects.requireNonNull(id);
        Objects.requireNonNull(companyName);
        Objects.requireNonNull(contactPerson);
        Objects.requireNonNull(phoneNumber);
        Objects.requireNonNull(emailAddress);
        Objects.requireNonNull(fullAddress);
        Objects.requireNonNull(city);
        Objects.requireNonNull(state);
        Objects.requireNonNull(pinCode);
        Objects.requireNonNull(productsSupplied);
        Objects.requireNonNull(paymentTerms);
        Objects.requireNonNull(additionalNotes);
        Objects.requireNonNull(status);
        Objects.requireNonNull(addedDate);
        purchaseHistory = List.copyOf(purchaseHistory);
    }

    public String supplierCode() {
        return id;
    }
}
