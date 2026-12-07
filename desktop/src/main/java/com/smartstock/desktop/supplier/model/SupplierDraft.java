package com.smartstock.desktop.supplier.model;

import java.util.Objects;

public record SupplierDraft(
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
        String additionalNotes) {

    public SupplierDraft {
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
    }

    public static SupplierDraft from(Supplier supplier) {
        return new SupplierDraft(
                supplier.companyName(),
                supplier.contactPerson(),
                supplier.phoneNumber(),
                supplier.emailAddress(),
                supplier.fullAddress(),
                supplier.city(),
                supplier.state(),
                supplier.pinCode(),
                supplier.productsSupplied(),
                supplier.paymentTerms(),
                supplier.additionalNotes());
    }
}
