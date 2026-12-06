package com.smartstock.desktop.reports;

import com.smartstock.desktop.reports.service.ReportsCsvExporter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ReportsCsvExporterTest {
    @TempDir Path temp;

    @Test void writesEscapedValuesAndPreservesPreciseDecimalAndIsoDateText() throws Exception {
        Path csv = temp.resolve("report.csv");
        ReportsCsvExporter.write(csv, List.of("Product", "Amount", "Date"),
                List.of(List.of("Milk, \"Fresh\"", "12.3456", "2026-12-06")));
        assertEquals("\"Product\",\"Amount\",\"Date\"\r\n\"Milk, \"\"Fresh\"\"\",\"12.3456\",\"2026-12-06\"\r\n",
                Files.readString(csv));
    }
}
