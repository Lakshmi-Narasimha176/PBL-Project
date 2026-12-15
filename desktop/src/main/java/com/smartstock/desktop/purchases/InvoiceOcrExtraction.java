package com.smartstock.desktop.purchases;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record InvoiceOcrExtraction(String supplierName, String invoiceNumber, LocalDate invoiceDate,
        List<Line> lines, int pageCount, List<String> warnings) {
    public InvoiceOcrExtraction {
        lines = List.copyOf(lines);
        warnings = List.copyOf(warnings);
    }
    public InvoiceOcrExtraction(String supplierName, String invoiceNumber, LocalDate invoiceDate, List<Line> lines) {
        this(supplierName, invoiceNumber, invoiceDate, lines, 0, List.of());
    }

    public record Line(String productName, BigDecimal quantity, BigDecimal unitCost) { }
}
