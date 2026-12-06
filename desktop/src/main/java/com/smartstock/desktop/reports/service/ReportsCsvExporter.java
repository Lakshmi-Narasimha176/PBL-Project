package com.smartstock.desktop.reports.service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ReportsCsvExporter {
    private ReportsCsvExporter() {}

    public static void write(Path path, List<String> headers, List<List<String>> rows) throws IOException {
        StringBuilder csv = new StringBuilder();
        appendRow(csv, headers);
        rows.forEach(row -> appendRow(csv, row));
        Files.writeString(path, csv, StandardCharsets.UTF_8);
    }

    private static void appendRow(StringBuilder out, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) out.append(',');
            String value = cells.get(i) == null ? "" : cells.get(i);
            out.append('"').append(value.replace("\"", "\"\"")).append('"');
        }
        out.append("\r\n");
    }
}
