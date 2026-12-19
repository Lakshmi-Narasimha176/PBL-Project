package com.smartstock.desktop.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import org.apache.pdfbox.Loader;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.Test;

class InvoiceOcrServiceTest {
    @TempDir Path temporaryDirectory;

    @Test
    void recognizesFieldsFromARealInvoiceImage() throws Exception {
        Path imagePath = temporaryDirectory.resolve("sample-invoice.png");
        BufferedImage image = new BufferedImage(1500, 620, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
            graphics.setColor(Color.BLACK);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 54));
            graphics.drawString("ABC WHOLESALE", 80, 110);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 44));
            graphics.drawString("INVOICE NO: INV12345", 80, 210);
            graphics.drawString("INVOICE DATE: 10/12/2026", 80, 300);
            graphics.drawString("RICE 2 10.50 21.00", 80, 410);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", imagePath.toFile());

        InvoiceOcrExtraction result = new InvoiceOcrService().extract(imagePath);

        assertEquals("INV12345", result.invoiceNumber());
        assertEquals(java.time.LocalDate.of(2026, 12, 10), result.invoiceDate());
        assertEquals(1, result.lines().size());
    }

    @Test
    void extractsSupplierInvoiceDateAndTableLineFromReviewedOcrText() {
        InvoiceOcrExtraction extraction = InvoiceOcrService.parse("""
                ACME Foods Wholesale
                Invoice No: INV-1234
                Invoice Date: 10/12/2026
                Rice 2 10.50 21.00
                Grand Total 21.00
                """);

        assertEquals("ACME Foods Wholesale", extraction.supplierName());
        assertEquals("INV-1234", extraction.invoiceNumber());
        assertEquals(java.time.LocalDate.of(2026, 12, 10), extraction.invoiceDate());
        assertEquals(1, extraction.lines().size());
        assertEquals("Rice", extraction.lines().getFirst().productName());
        assertEquals(new BigDecimal("2"), extraction.lines().getFirst().quantity());
        assertEquals(new BigDecimal("10.50"), extraction.lines().getFirst().unitCost());
    }

    @Test
    void extractsReviewedLotAndExpirySuggestionsIncludingDevanagariDigits() {
        InvoiceOcrExtraction extraction = InvoiceOcrService.parse("""
                Vendor Foods
                Rice २ 10.50 21.00 Batch No: LOT-A1 Expiry Date: 31/12/2027
                """);

        assertEquals(1, extraction.lines().size());
        assertEquals(new BigDecimal("2"), extraction.lines().getFirst().quantity());
        assertEquals("LOT-A1", extraction.lines().getFirst().batchNumber());
        assertEquals(java.time.LocalDate.of(2027, 12, 31), extraction.lines().getFirst().expiryDate());
    }

    @Test
    void recognizesExplicitDiscountAndTaxAsSuggestionsForOwnerReview() {
        InvoiceOcrExtraction extraction = InvoiceOcrService.parse("""
                Vendor Foods
                Toor dal 3 kg Rs 80 Discount 5 GST 5%
                """);

        assertEquals(1, extraction.lines().size());
        assertEquals("kg", extraction.lines().getFirst().unit());
        assertEquals(new BigDecimal("5"), extraction.lines().getFirst().discountAmount());
        assertEquals(new BigDecimal("5"), extraction.lines().getFirst().taxRate());
    }

    @Test
    void rejectsPdfBeyondSupportedPageLimitWithoutSilentlyDroppingPages() throws Exception {
        Path pdfPath = temporaryDirectory.resolve("too-many-pages.pdf");
        try (var document = new org.apache.pdfbox.pdmodel.PDDocument()) {
            for (int i = 0; i < 6; i++) document.addPage(new org.apache.pdfbox.pdmodel.PDPage());
            document.save(pdfPath.toFile());
        }
        var error = assertThrows(java.io.IOException.class, () -> new InvoiceOcrService().extract(pdfPath));
        assertTrue(error.getMessage().contains("up to 5 pages"));
    }

    @Test
    void ignoresMalformedDateAndLinesInsteadOfInventingValues() {
        InvoiceOcrExtraction extraction = InvoiceOcrService.parse("""
                Vendor One
                Invoice No: INV-55
                Date: 31/02/2026
                Rice xx 10 20
                """);

        assertNull(extraction.invoiceDate());
        assertEquals(0, extraction.lines().size());
    }

    @Test
    void acceptsCommonRasterFormatsAndPackagesUnsupportedBackendFormatsAsPdf() throws Exception {
        ImageIO.scanForPlugins();
        BufferedImage source = new BufferedImage(160, 80, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = source.createGraphics();
        try { graphics.setColor(Color.WHITE); graphics.fillRect(0, 0, 160, 80); }
        finally { graphics.dispose(); }
        for (String format : List.of("bmp", "gif", "tiff", "pnm", "tga")) {
            var writer = ImageIO.getImageWritersByFormatName(format);
            assertTrue(writer.hasNext(), "writer registered for " + format);
            Path image = temporaryDirectory.resolve("source." + format);
            assertTrue(ImageIO.write(source, format, image.toFile()), "writer for " + format);
            Path upload = new InvoiceOcrService().prepareUpload(image);
            try {
                assertEquals(".pdf", upload.toString().substring(upload.toString().lastIndexOf('.')),
                        "backend upload format for " + format);
                try (var pdf = Loader.loadPDF(upload.toFile())) { assertEquals(1, pdf.getNumberOfPages()); }
            } finally { if (!image.equals(upload)) java.nio.file.Files.deleteIfExists(upload); }
        }
    }
}
