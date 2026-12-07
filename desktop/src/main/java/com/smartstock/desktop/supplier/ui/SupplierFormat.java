package com.smartstock.desktop.supplier.ui;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

final class SupplierFormat {
    private static final DecimalFormat MONEY = new DecimalFormat("#,##0.00");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy");

    private SupplierFormat() {
    }

    static String money(BigDecimal amount) {
        return MONEY.format(amount);
    }

    static String date(LocalDate date) {
        return date == null ? "—" : DATE.format(date);
    }
}
