package com.smartstock.desktop.supplier.service;

import java.util.Map;

public final class SupplierValidationException extends IllegalArgumentException {
    private final Map<String, String> errors;

    public SupplierValidationException(Map<String, String> errors) {
        super("Supplier information contains validation errors");
        this.errors = Map.copyOf(errors);
    }

    public Map<String, String> errors() {
        return errors;
    }
}
