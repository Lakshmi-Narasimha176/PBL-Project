package com.smartstock.desktop.analytics.model;

public enum RiskLevel {
    CRITICAL("Critical"),
    HIGH("High"),
    MEDIUM("Medium"),
    LOW("Low");

    private final String label;

    RiskLevel(String label) {
        this.label = label;
    }

    @Override
    public String toString() {
        return label;
    }
}
