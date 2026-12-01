package com.smartstock.desktop.billing.model;

public enum PaymentMethod {
    CASH("Cash"),
    UPI("UPI"),
    CARD("Card");

    private final String label;

    PaymentMethod(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
