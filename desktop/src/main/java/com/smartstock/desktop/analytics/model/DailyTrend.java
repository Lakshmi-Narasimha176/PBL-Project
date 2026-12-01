package com.smartstock.desktop.analytics.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DailyTrend(LocalDate date, BigDecimal sales, BigDecimal purchases) {
}
