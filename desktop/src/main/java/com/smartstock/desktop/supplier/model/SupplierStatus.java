package com.smartstock.desktop.supplier.model;

public enum SupplierStatus {
    ACTIVE("Active"),
    INACTIVE("Inactive");

    private final String label;

    SupplierStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
