package com.smartstock.desktop.analytics.model;

import java.time.LocalDate;

public enum DateRange {
    TODAY("Today", 1),
    DAYS_7("7 days", 7),
    DAYS_30("30 days", 30),
    DAYS_90("90 days", 90);

    private final String label;
    private final int numberOfDays;

    DateRange(String label, int numberOfDays) {
        this.label = label;
        this.numberOfDays = numberOfDays;
    }

    public LocalDate startDate(LocalDate endDate) {
        return endDate.minusDays(numberOfDays - 1L);
    }

    public int numberOfDays() {
        return numberOfDays;
    }

    @Override
    public String toString() {
        return label;
    }
}
