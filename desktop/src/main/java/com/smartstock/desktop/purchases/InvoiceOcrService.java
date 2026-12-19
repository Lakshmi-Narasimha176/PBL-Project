package com.smartstock.desktop.purchases;

import java.awt.image.BufferedImage;
import java.awt.Graphics2D;
import java.awt.image.RescaleOp;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Iterator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import net.sourceforge.tess4j.Tesseract;
import net.sourceforge.tess4j.TesseractException;
import net.sourceforge.tess4j.util.LoadLibs;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;

/** Local English OCR for invoice images and PDF scans. OCR is a suggestion and always needs owner review. */
public final class InvoiceOcrService {
    public static final long MAX_FILE_BYTES = 20L * 1024 * 1024;
    private static final int MAX_PDF_PAGES = 5;
    private static final long MAX_IMAGE_PIXELS = 25_000_000L;
    private static final Pattern INVOICE = Pattern.compile(
            "(?:invoice|bill)\\s*(?:no\\.?|number|#)\\s*[:#-]?\\s*([A-Z0-9/-]{3,})", Pattern.CASE_INSENSITIVE);
    private static final Pattern DATE = Pattern.compile(
            "(?:invoice\\s*)?date\\s*[:#-]?\\s*(\\d{1,4}[./-]\\d{1,2}[./-]\\d{1,4})", Pattern.CASE_INSENSITIVE);
    private static final Pattern ITEM = Pattern.compile(
            "^(.{2,}?)\\s+(\\d+(?:\\.\\d{1,4})?)\\s+(?:₹|rs\\.?\\s*)?(\\d+(?:,\\d{3})*(?:\\.\\d{1,4})?)\\s+(?:₹|rs\\.?\\s*)?(\\d+(?:,\\d{3})*(?:\\.\\d{1,4})?)\\s*$",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern LABELED_ITEM = Pattern.compile(
            "^(.+?)\\s+([\\d.]+)\\s*(kg|g|litres?|liters?|l|pcs?|packs?|quintals?)\\s+(?:₹|rs\\.?\\s*)?([\\d,]+(?:\\.\\d+)?)\\s*(?:discount|disc\\.?)\\s*[:=-]?\\s*([\\d,]+(?:\\.\\d+)?)\\s*(?:gst|tax)\\s*[:=-]?\\s*([\\d.]+)\\s*%?",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern BATCH = Pattern.compile(
            "\\b(?:batch|lot)(?:\\s*(?:no\\.?|number|#))?\\s*[:#=-]\\s*([\\p{L}\\p{N}/_-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern EXPIRY = Pattern.compile(
            "\\b(?:expiry|exp|expires)(?:\\s*date)?\\s*[:#=-]\\s*(\\d{1,4}[./-]\\d{1,2}[./-]\\d{1,4})", Pattern.CASE_INSENSITIVE);

    public InvoiceOcrExtraction extract(Path file) throws IOException {
        long size = Files.size(file);
        if (size == 0 || size > MAX_FILE_BYTES) {
            throw new IOException("Invoice file must be between 1 byte and 20 MB.");
        }
        List<BufferedImage> pages = new ArrayList<>();
        if (isPdf(file)) {
            try (PDDocument document = Loader.loadPDF(file.toFile())) {
                if (document.isEncrypted()) throw new IOException("Password-protected PDFs are not supported.");
                if (document.getNumberOfPages() == 0) throw new IOException("The PDF has no pages.");
                if (document.getNumberOfPages() > MAX_PDF_PAGES) {
                    throw new IOException("This PDF has " + document.getNumberOfPages()
                            + " pages. Desktop OCR supports up to " + MAX_PDF_PAGES + " pages per invoice.");
                }
                PDFRenderer renderer = new PDFRenderer(document);
                for (int i = 0; i < document.getNumberOfPages(); i++) {
                    PDRectangle bounds = document.getPage(i).getMediaBox();
                    double width = bounds.getWidth() * 180 / 72;
                    double height = bounds.getHeight() * 180 / 72;
                    if (width * height > MAX_IMAGE_PIXELS) {
                        throw new IOException("Invoice PDF page dimensions exceed the supported limit.");
                    }
                    pages.add(renderer.renderImageWithDPI(i, 180));
                }
            }
        } else {
            pages.addAll(readImagePages(file));
        }

        Tesseract engine = new Tesseract();
        engine.setLanguage(System.getProperty("smartstock.ocr.languages", "eng"));
        try {
            engine.setDatapath(System.getProperty("smartstock.ocr.tessdata",
                    LoadLibs.extractTessResources("tessdata").getAbsolutePath()));
            StringBuilder text = new StringBuilder();
            for (BufferedImage page : pages) {
                String recognized = engine.doOCR(page);
                if (recognized.trim().length() < 24) {
                    String enhanced = engine.doOCR(enhanceForOcr(page));
                    if (enhanced.trim().length() > recognized.trim().length()) recognized = enhanced;
                }
                text.append(recognized).append('\n');
            }
            InvoiceOcrExtraction parsed = parse(text.toString());
            List<String> warnings = new ArrayList<>(parsed.warnings());
            warnings.add("A calibrated confidence score is unavailable in the desktop OCR runtime; verify every field against the original.");
            return new InvoiceOcrExtraction(parsed.supplierName(), parsed.invoiceNumber(), parsed.invoiceDate(),
                    parsed.lines(), pages.size(), warnings);
        } catch (TesseractException | UnsatisfiedLinkError error) {
            throw new IOException("Local OCR is unavailable. Check the desktop OCR runtime installation.", error);
        }
    }

    /** The backend stores PDF/JPEG/PNG only; preserve those, and package other decoded formats as a PDF. */
    public Path prepareUpload(Path file) throws IOException {
        if (isPdf(file)) return file;
        String format = imageFormat(file).toLowerCase(Locale.ROOT);
        if (format.equals("png") || format.equals("jpeg") || format.equals("jpg")) {
            return file;
        }
        List<BufferedImage> pages = readImagePages(file);
        Path normalized = Files.createTempFile("smartstock-invoice-", ".pdf");
        try (PDDocument document = new PDDocument()) {
            for (BufferedImage image : pages) {
                PDPage page = new PDPage(PDRectangle.LETTER);
                document.addPage(page);
                float margin = 24f;
                float scale = Math.min((page.getMediaBox().getWidth() - 2 * margin) / image.getWidth(),
                        (page.getMediaBox().getHeight() - 2 * margin) / image.getHeight());
                float width = image.getWidth() * scale;
                float height = image.getHeight() * scale;
                PDPageContentStream content = new PDPageContentStream(document, page);
                content.drawImage(LosslessFactory.createFromImage(document, image),
                        (page.getMediaBox().getWidth() - width) / 2, (page.getMediaBox().getHeight() - height) / 2,
                        width, height);
                content.close();
            }
            document.save(normalized.toFile());
        } catch (IOException | RuntimeException error) {
            Files.deleteIfExists(normalized);
            throw error;
        }
        if (Files.size(normalized) > MAX_FILE_BYTES) {
            Files.deleteIfExists(normalized);
            throw new IOException("The converted invoice exceeds the 20 MB upload limit.");
        }
        return normalized;
    }

    private static List<BufferedImage> readImagePages(Path file) throws IOException {
        long size = Files.size(file);
        if (size < 1 || size > MAX_FILE_BYTES) throw new IOException("Invoice file must be between 1 byte and 20 MB.");
        ImageIO.scanForPlugins();
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) throw new IOException("Choose a supported raster image invoice.");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("This image format is not supported or the file is invalid.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, false, true);
                int count;
                try { count = reader.getNumImages(true); }
                catch (UnsupportedOperationException unsupported) { count = 1; }
                if (count < 1) throw new IOException("The image contains no readable frames.");
                if (count > MAX_PDF_PAGES) throw new IOException("This image has " + count
                        + " frames. Desktop OCR supports up to " + MAX_PDF_PAGES + " frames per invoice.");
                List<BufferedImage> images = new ArrayList<>();
                for (int i = 0; i < count; i++) {
                    if ((long) reader.getWidth(i) * reader.getHeight(i) > MAX_IMAGE_PIXELS) {
                        throw new IOException("Invoice image dimensions exceed the supported limit.");
                    }
                    BufferedImage image = reader.read(i);
                    if (image == null) continue;
                    if ((long) image.getWidth() * image.getHeight() > MAX_IMAGE_PIXELS) {
                        throw new IOException("Invoice image dimensions exceed the supported limit.");
                    }
                    images.add(image);
                }
                if (images.isEmpty()) throw new IOException("The image contains no readable frames.");
                return images;
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean isPdf(Path file) throws IOException {
        try (var input = Files.newInputStream(file)) {
            byte[] signature = input.readNBytes(5);
            return signature.length == 5 && signature[0] == '%' && signature[1] == 'P'
                    && signature[2] == 'D' && signature[3] == 'F' && signature[4] == '-';
        }
    }

    private static String imageFormat(Path file) throws IOException {
        ImageIO.scanForPlugins();
        try (ImageInputStream input = ImageIO.createImageInputStream(file.toFile())) {
            if (input == null) throw new IOException("Choose a supported raster image invoice.");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("This image format is not supported or the file is invalid.");
            ImageReader reader = readers.next();
            try { return reader.getFormatName(); }
            finally { reader.dispose(); }
        }
    }

    public static InvoiceOcrExtraction parse(String text) {
        List<String> sourceLines = text.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
        StringBuilder normalized = new StringBuilder();
        text.codePoints().forEach(codePoint -> normalized.appendCodePoint(
                codePoint >= 0x966 && codePoint <= 0x96f ? '0' + codePoint - 0x966 : codePoint));
        text = normalized.toString();
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
        String invoice = firstMatch(INVOICE, text);
        String dateText = firstMatch(DATE, text);
        LocalDate date = dateText == null ? null : parseDate(dateText);
        String supplier = lines.stream().filter(line -> line.length() >= 3 && line.length() <= 80)
                .filter(line -> !line.matches("(?i)^(invoice|tax invoice|bill to|ship to|date|gstin|phone|www\\.).*"))
                .findFirst().orElse(null);
        List<InvoiceOcrExtraction.Line> items = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            String sourceLine = sourceLines.get(index);
            String rawLine = lines.get(index);
            String batch = firstMatch(BATCH, sourceLine);
            String expiryText = firstMatch(EXPIRY, sourceLine);
            LocalDate expiry = expiryText == null ? null : parseDate(normalizeDigits(expiryText));
            String line = BATCH.matcher(rawLine).replaceAll(" ");
            line = EXPIRY.matcher(line).replaceAll(" ").trim();
            Matcher labeled = LABELED_ITEM.matcher(line);
            if (labeled.find()) {
                try {
                    var quantity = new java.math.BigDecimal(labeled.group(2));
                    var unitCost = new java.math.BigDecimal(labeled.group(4).replace(",", ""));
                    var discount = new java.math.BigDecimal(labeled.group(5).replace(",", ""));
                    var taxRate = new java.math.BigDecimal(labeled.group(6));
                    if (quantity.signum() > 0 && unitCost.signum() >= 0 && discount.signum() >= 0 && taxRate.signum() >= 0) {
                        items.add(new InvoiceOcrExtraction.Line(labeled.group(1).trim(), quantity, unitCost,
                                discount, taxRate, labeled.group(3), batch, expiry));
                    }
                } catch (NumberFormatException ignored) { }
                continue;
            }
            Matcher match = ITEM.matcher(line);
            if (!match.matches() || match.group(1).trim().matches("(?i)^(subtotal|total|tax|discount|grand total).*")) continue;
            try {
                var quantity = new java.math.BigDecimal(match.group(2));
                var unitCost = new java.math.BigDecimal(match.group(3).replace(",", ""));
                if (quantity.signum() > 0 && unitCost.signum() >= 0) {
                    items.add(new InvoiceOcrExtraction.Line(match.group(1).trim(), quantity, unitCost,
                            java.math.BigDecimal.ZERO, java.math.BigDecimal.ZERO, null, batch, expiry));
                }
            } catch (NumberFormatException ignored) {
                // OCR can produce malformed numeric text; omit it and require manual entry.
            }
        }
        List<String> warnings = items.isEmpty() ? List.of("No table-like item lines were recognized.") : List.of();
        return new InvoiceOcrExtraction(supplier, invoice, date, items, 0, warnings);
    }

    private static BufferedImage enhanceForOcr(BufferedImage source) {
        BufferedImage gray = new BufferedImage(source.getWidth(), source.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D graphics = gray.createGraphics();
        try { graphics.drawImage(source, 0, 0, null); } finally { graphics.dispose(); }
        return new RescaleOp(1.25f, -20f, null).filter(gray, null);
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static String normalizeDigits(String value) {
        StringBuilder normalized = new StringBuilder();
        value.codePoints().forEach(codePoint -> normalized.appendCodePoint(
                codePoint >= 0x966 && codePoint <= 0x96f ? '0' + codePoint - 0x966 : codePoint));
        return normalized.toString();
    }

    private static LocalDate parseDate(String raw) {
        try {
            String[] part = raw.split("[./-]");
            int year, month, day;
            if (part[0].length() == 4) {
                year = Integer.parseInt(part[0]); month = Integer.parseInt(part[1]); day = Integer.parseInt(part[2]);
            } else {
                day = Integer.parseInt(part[0]); month = Integer.parseInt(part[1]); year = Integer.parseInt(part[2]);
                if (year < 100) year += year < 70 ? 2000 : 1900;
            }
            return LocalDate.of(year, month, day);
        } catch (DateTimeException | NumberFormatException ignored) {
            return null;
        }
    }
}
