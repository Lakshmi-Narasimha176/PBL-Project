package com.smartstock.desktop.purchases;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceOcrExtraction(String supplierName, String invoiceNumber, LocalDate invoiceDate,
        List<Line> lines) {
    public InvoiceOcrExtraction {
        lines = List.copyOf(lines);
    }

    public record Line(String productName, BigDecimal quantity, BigDecimal unitCost) { }
}
