package com.smartstock.desktop.purchases;

import java.awt.image.BufferedImage;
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
                    throw new IOException("Invoice PDFs support up to " + MAX_PDF_PAGES + " pages.");
                }
                PDFRenderer renderer = new PDFRenderer(document);
                for (int i = 0; i < Math.min(document.getNumberOfPages(), MAX_PDF_PAGES); i++) {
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
            for (BufferedImage page : pages) text.append(engine.doOCR(prepareForRecognition(page))).append('\n');
            return parse(text.toString());
        } catch (TesseractException | UnsatisfiedLinkError error) {
            throw new IOException("Local OCR is unavailable. Check the desktop OCR runtime installation.", error);
        }
    }

    private static BufferedImage prepareForRecognition(BufferedImage image) {
        BufferedImage gray = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_BYTE_GRAY);
        var graphics = gray.createGraphics();
        try {
            graphics.setColor(java.awt.Color.WHITE);
            graphics.fillRect(0, 0, gray.getWidth(), gray.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally { graphics.dispose(); }
        var raster = gray.getRaster();
        int[] histogram = new int[256];
        for (int y = 0; y < gray.getHeight(); y++)
            for (int x = 0; x < gray.getWidth(); x++) histogram[raster.getSample(x, y, 0)]++;
        long cutoff = (long) gray.getWidth() * gray.getHeight() / 100;
        int low = 0, high = 255;
        long count = 0;
        while (low < 255 && count + histogram[low] <= cutoff) count += histogram[low++];
        count = 0;
        while (high > low && count + histogram[high] <= cutoff) count += histogram[high--];
        if (high - low < 20) return gray;
        int[] lookup = new int[256];
        for (int i = 0; i < 256; i++) lookup[i] = Math.max(0, Math.min(255, (i - low) * 255 / (high - low)));
        for (int y = 0; y < gray.getHeight(); y++)
            for (int x = 0; x < gray.getWidth(); x++) raster.setSample(x, y, 0, lookup[raster.getSample(x, y, 0)]);
        return gray;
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
                List<BufferedImage> images = new ArrayList<>();
                for (int i = 0; i < Math.min(count, MAX_PDF_PAGES); i++) {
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
        StringBuilder normalized = new StringBuilder();
        text.codePoints().forEach(c -> normalized.appendCodePoint(
                c >= 0x966 && c <= 0x96f ? '0' + c - 0x966 : c));
        text = normalized.toString();
        List<String> lines = text.lines().map(String::trim).filter(line -> !line.isBlank()).toList();
        String invoice = firstMatch(INVOICE, text);
        String dateText = firstMatch(DATE, text);
        LocalDate date = dateText == null ? null : parseDate(dateText);
        String supplier = lines.stream().filter(line -> line.length() >= 3 && line.length() <= 80)
                .filter(line -> !line.matches("(?i)^(invoice|tax invoice|bill to|ship to|date|gstin|phone|www\\.).*"))
                .findFirst().orElse(null);
        List<InvoiceOcrExtraction.Line> items = new ArrayList<>();
        for (String rawLine : lines) {
            String batch = firstMatch(Pattern.compile("\\b(?:batch|lot)(?:\\s*(?:no\\.?|number|#))?\\s*[:#=-]\\s*([\\p{L}\\p{N}/_-]+)", Pattern.CASE_INSENSITIVE), rawLine);
            String expiryText = firstMatch(Pattern.compile("\\b(?:expiry|exp|expires)(?:\\s*date)?\\s*[:#=-]\\s*(\\d{1,4}[./-]\\d{1,2}[./-]\\d{1,4})", Pattern.CASE_INSENSITIVE), rawLine);
            LocalDate expiry = expiryText == null ? null : parseDate(expiryText);
            String line = rawLine.replaceFirst("(?iu)\\s+\\b(?:batch|lot|expiry|exp|expires)(?:\\s*(?:no\\.?|number|date|#))?\\s*[:#=-].*$", "").trim();
            Matcher labeled = LABELED_ITEM.matcher(line);
            if (labeled.find()) {
                try {
                    var quantity = new java.math.BigDecimal(labeled.group(2));
                    var cost = new java.math.BigDecimal(labeled.group(4).replace(",", ""));
                    var discount = new java.math.BigDecimal(labeled.group(5).replace(",", ""));
                    var tax = new java.math.BigDecimal(labeled.group(6));
                    if (quantity.signum() > 0) items.add(new InvoiceOcrExtraction.Line(
                            labeled.group(1).trim(), quantity, cost, discount, tax, labeled.group(3), batch, expiry));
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
        return new InvoiceOcrExtraction(supplier, invoice, date, items);
    }

    private static String firstMatch(Pattern pattern, String text) {
        Matcher matcher = pattern.matcher(text);
        return matcher.find() ? matcher.group(1) : null;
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
