package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.purchases.InvoiceOcrExtraction;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import java.awt.Desktop;
import javafx.util.StringConverter;

/** Owner-review form for local OCR suggestions; inventory changes only through the later receipt workflow. */
final class InvoiceOcrReviewView extends VBox {
    private final BackendApi api;
    private final Path file;
    private final Consumer<String> completed;
    private final ComboBox<SupplierInfo> supplier = new ComboBox<>();
    private final TextField invoiceNumber = new TextField();
    private final DatePicker invoiceDate = new DatePicker();
    private final DatePicker purchasedDate = new DatePicker(LocalDate.now());
    private final VBox lines = new VBox(6);
    private final Label status = new Label();
    private final List<LineEditor> editors = new ArrayList<>();
    private final Button confirm = new Button("Confirm and create purchase draft");

    InvoiceOcrReviewView(BackendApi api, Path file, InvoiceOcrExtraction extraction,
            List<SupplierInfo> suppliers, List<ProductInfo> products, Consumer<String> completed) {
        super(10);
        this.api = api;
        this.file = file;
        this.completed = completed;
        setPadding(new Insets(14));
        supplier.setId("invoice-ocr-supplier");
        invoiceNumber.setId("invoice-ocr-number");
        invoiceDate.setId("invoice-ocr-date");
        purchasedDate.setId("invoice-ocr-purchase-date");
        supplier.getItems().setAll(suppliers.stream().filter(SupplierInfo::active).toList());
        supplier.setConverter(converter(SupplierInfo::name));
        supplier.setPromptText("Match supplier (required)");
        if (extraction.supplierName() != null) {
            String wanted = normalize(extraction.supplierName());
            supplier.getItems().stream().filter(value -> normalize(value.name()).equals(wanted))
                    .findFirst().ifPresent(supplier::setValue);
        }
        invoiceNumber.setPromptText("Supplier invoice number (required for duplicate protection)");
        invoiceNumber.setText(value(extraction.invoiceNumber()));
        invoiceDate.setValue(extraction.invoiceDate());
        for (InvoiceOcrExtraction.Line line : extraction.lines()) addLine(line, products);
        if (!extraction.warnings().isEmpty()) status.setText(String.join(" ", extraction.warnings()));
        else status.setText("OCR confidence score is unavailable on desktop. Verify all extracted values against the original invoice.");

        Button addLine = new Button("Add line manually");
        addLine.setOnAction(event -> addLine(null, products));
        confirm.setOnAction(event -> submit());
        Button cancel = new Button("Cancel OCR review");
        cancel.setOnAction(event -> completed.accept("Invoice review cancelled."));
        Button openOriginal = new Button("Open original invoice");
        openOriginal.setOnAction(event -> {
            try { Desktop.getDesktop().open(file.toFile()); }
            catch (Exception error) { status.setText("Could not open the original invoice with the system viewer."); }
        });
        getChildren().addAll(new Label("Review OCR suggestions · " + file.getFileName()),
                new Label("OCR is an estimate. Check the original invoice and correct every field."),
                new HBox(8, new Label("Supplier"), supplier, new Label("Invoice number"), invoiceNumber),
                new HBox(8, new Label("Invoice date"), invoiceDate, new Label("Purchase date"), purchasedDate),
                new Label("Invoice lines · match a product and verify quantity and unit purchase price"), lines,
                addLine, status, new HBox(8, openOriginal, confirm, cancel));
    }

    private void addLine(InvoiceOcrExtraction.Line suggestion, List<ProductInfo> products) {
        ComboBox<ProductInfo> product = new ComboBox<>();
        product.setId("invoice-ocr-product-" + (editors.size() + 1));
        product.getItems().setAll(products.stream().filter(ProductInfo::active).toList());
        product.setConverter(converter(ProductInfo::name));
        product.setPromptText("Match product (required)");
        TextField quantity = new TextField(suggestion == null ? "1" : suggestion.quantity().toPlainString());
        quantity.setId("invoice-ocr-quantity-" + (editors.size() + 1));
        quantity.setPromptText("Quantity");
        TextField unitCost = new TextField(suggestion == null ? "0" : suggestion.unitCost().toPlainString());
        unitCost.setId("invoice-ocr-unit-cost-" + (editors.size() + 1));
        unitCost.setPromptText("Unit price");
        TextField discount = new TextField(suggestion == null ? "0" : suggestion.discountAmount().toPlainString());
        discount.setId("invoice-ocr-discount-" + (editors.size() + 1));
        discount.setPromptText("Line discount");
        TextField taxRate = new TextField(suggestion == null ? "0" : suggestion.taxRate().toPlainString());
        taxRate.setId("invoice-ocr-tax-rate-" + (editors.size() + 1));
        taxRate.setPromptText("Tax %");
        TextField batchNumber = new TextField(suggestion == null ? "" : value(suggestion.batchNumber()));
        batchNumber.setId("invoice-ocr-batch-" + (editors.size() + 1));
        batchNumber.setPromptText("Suggested lot number");
        DatePicker expiryDate = new DatePicker(suggestion == null ? null : suggestion.expiryDate());
        expiryDate.setId("invoice-ocr-expiry-" + (editors.size() + 1));
        expiryDate.setPromptText("Suggested expiry date");
        Label source = new Label(suggestion == null ? "Manual" : "OCR: " + suggestion.productName());
        if (suggestion != null) {
            String wanted = normalize(suggestion.productName());
            List<ProductInfo> exact = products.stream().filter(ProductInfo::active)
                    .filter(candidate -> normalize(candidate.name()).equals(wanted)
                            || (candidate.sku() != null && normalize(candidate.sku()).equals(wanted))).toList();
            if (exact.size() == 1) product.setValue(exact.getFirst());
        }
        LineEditor editor = new LineEditor(product, quantity, unitCost, discount, taxRate, batchNumber, expiryDate);
        editors.add(editor);
        Button remove = new Button("Remove");
        remove.setOnAction(event -> { editors.remove(editor); lines.getChildren().remove(editor.row()); });
        HBox row;
        if (suggestion != null && product.getValue() == null) {
            ComboBox<String> unit = new ComboBox<>();
            unit.setId("invoice-ocr-new-unit-" + (editors.size()));
            unit.getItems().setAll("piece", "pack", "g", "kg", "ml", "L");
            unit.setPromptText("Unit for new product");
            Button create = new Button("Create catalog product (zero stock)");
            create.setOnAction(event -> createCatalogProduct(editor, suggestion, unit, create));
            row = new HBox(8, source, product, quantity, unitCost, discount, taxRate, batchNumber, expiryDate, unit, create, remove);
        } else {
            row = new HBox(8, source, product, quantity, unitCost, discount, taxRate, batchNumber, expiryDate, remove);
        }
        row.setId("invoice-ocr-line-" + editors.size());
        editor.setRow(row);
        HBox.setHgrow(product, Priority.ALWAYS);
        lines.getChildren().add(row);
    }

    private void createCatalogProduct(LineEditor editor, InvoiceOcrExtraction.Line suggestion,
            ComboBox<String> unit, Button createButton) {
        if (unit.getValue() == null) {
            status.setText("Choose the product unit before adding it to the catalog.");
            return;
        }
        BigDecimal cost;
        try { cost = new BigDecimal(editor.unitCost().getText().trim()); }
        catch (NumberFormatException invalid) { status.setText("Enter a valid purchase price before adding this product."); return; }
        if (cost.signum() < 0) { status.setText("Purchase price cannot be negative."); return; }
        String message = "Add " + suggestion.productName() + " as a " + unit.getValue()
                + " product at " + cost.toPlainString() + " purchase cost and zero opening stock? "
                + "The reviewed invoice draft and later receipt remain separate steps.";
        if (new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.CANCEL, ButtonType.OK)
                .showAndWait().filter(ButtonType.OK::equals).isEmpty()) return;
        createButton.setDisable(true);
        status.setText("Adding the reviewed catalog product with zero stock…");
        api.createProduct(new CreateProductRequest(suggestion.productName(), null, null, unit.getValue(), cost,
                null, BigDecimal.ZERO, BigDecimal.ZERO)).whenComplete((created, error) -> Platform.runLater(() -> {
            createButton.setDisable(false);
            if (error != null) {
                status.setText("Catalog product could not be created: "
                        + (error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
                return;
            }
            if (created == null) {
                status.setText("The backend did not return the new catalog product.");
                return;
            }
            if (!editor.product().getItems().stream().anyMatch(item -> item.id().equals(created.id()))) {
                editor.product().getItems().add(created);
            }
            editor.product().setValue(created);
            status.setText(created.name() + " was added with zero opening stock. Review the purchase and record receipt separately.");
        }));
    }

    private void submit() {
        if (supplier.getValue() == null || purchasedDate.getValue() == null
                || invoiceNumber.getText().isBlank() || editors.isEmpty()) {
            status.setText("Select a supplier, enter an invoice number and date, and add at least one line.");
            return;
        }
        List<Map<String, Object>> requestItems = new ArrayList<>();
        try {
            for (LineEditor editor : editors) {
                if (editor.product().getValue() == null) throw new IllegalArgumentException("Match every OCR line to a product.");
                BigDecimal quantity = new BigDecimal(editor.quantity().getText().trim());
                BigDecimal cost = new BigDecimal(editor.unitCost().getText().trim());
                BigDecimal discount = new BigDecimal(editor.discount().getText().trim());
                BigDecimal taxRate = new BigDecimal(editor.taxRate().getText().trim());
                if (quantity.signum() <= 0 || cost.signum() < 0 || discount.signum() < 0 || taxRate.signum() < 0) {
                    throw new IllegalArgumentException("Quantities must be positive; prices, discounts, and tax rates cannot be negative.");
                }
                if (discount.compareTo(quantity.multiply(cost)) > 0) {
                    throw new IllegalArgumentException("A line discount cannot exceed its pre-tax amount.");
                }
                Map<String, Object> line = new LinkedHashMap<>(Map.of("productId", editor.product().getValue().id(), "quantity", quantity,
                        "unitCost", cost, "discountAmount", discount, "taxRate", taxRate));
                if (!editor.batchNumber().getText().isBlank()) {
                    line.put("suggestedBatchNumber", editor.batchNumber().getText().trim());
                }
                if (editor.expiryDate().getValue() != null) {
                    line.put("suggestedExpiryDate", editor.expiryDate().getValue().toString());
                }
                requestItems.add(line);
            }
        } catch (NumberFormatException invalidNumber) {
            status.setText("Enter valid numeric quantities and unit prices.");
            return;
        } catch (IllegalArgumentException invalid) {
            status.setText(invalid.getMessage());
            return;
        }
        if (!new Alert(Alert.AlertType.CONFIRMATION,
                "Create this purchase draft using the reviewed invoice details? Stock will not change until you record receipt.",
                ButtonType.CANCEL, ButtonType.OK).showAndWait().filter(ButtonType.OK::equals).isPresent()) return;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("supplierId", supplier.getValue().id());
        body.put("purchasedAt", purchasedDate.getValue().atStartOfDay(ZoneId.systemDefault()).toInstant().toString());
        body.put("invoiceNumber", invoiceNumber.getText().trim());
        body.put("invoiceDate", invoiceDate.getValue() == null ? null : invoiceDate.getValue().toString());
        body.put("paymentStatus", "UNPAID");
        body.put("paymentMethod", null);
        body.put("notes", "Created from owner-reviewed desktop invoice OCR: " + file.getFileName());
        body.put("additionalCharges", BigDecimal.ZERO);
        body.put("items", requestItems);
        confirm.setDisable(true);
        setDisable(true);
        status.setText("Creating purchase draft and securely attaching invoice…");
        CompletableFuture.supplyAsync(() -> {
            try { return new com.smartstock.desktop.purchases.InvoiceOcrService().prepareUpload(file); }
            catch (java.io.IOException problem) { throw new java.util.concurrent.CompletionException(problem); }
        }).thenCompose(uploadFile -> {
            CompletableFuture<String> flow = api.purchases("POST", "", body).thenCompose(created -> {
                long id = created.path("id").asLong(0);
                if (id <= 0) return CompletableFuture.failedFuture(
                        new IllegalStateException("The backend did not return a purchase ID."));
                return api.uploadPurchaseInvoice(id, uploadFile)
                        .<String>handle((upload, error) -> error == null
                                ? "Purchase draft #" + id + " created and invoice stored securely. Stock is unchanged until receipt."
                                : "Purchase draft #" + id + " was created, but secure invoice upload failed. "
                                        + "Open the draft and retry attaching the invoice. "
                                        + (error.getCause() == null ? error.getMessage() : error.getCause().getMessage()));
            });
            return flow.whenComplete((ignored, error) -> {
                if (!uploadFile.toAbsolutePath().normalize().equals(file.toAbsolutePath().normalize())) {
                    try { java.nio.file.Files.deleteIfExists(uploadFile); }
                    catch (java.io.IOException ignoredDeleteError) { }
                }
            });
        }).whenComplete((message, error) -> Platform.runLater(() -> {
            if (error == null) completed.accept(message);
            else {
                setDisable(false);
                confirm.setDisable(false);
                Throwable cause = error.getCause() == null ? error : error.getCause();
                status.setText("Purchase was not created: " + cause.getMessage());
            }
        }));
    }

    private static String normalize(String value) {
        return value == null ? "" : java.text.Normalizer.normalize(value, java.text.Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}\\p{M}]", "");
    }
    private static String value(String value) { return value == null ? "" : value; }

    private static <T> StringConverter<T> converter(java.util.function.Function<T, String> toName) {
        return new StringConverter<>() {
            @Override public String toString(T item) { return item == null ? "" : toName.apply(item); }
            @Override public T fromString(String ignored) { return null; }
        };
    }

    private static final class LineEditor {
        private final ComboBox<ProductInfo> product;
        private final TextField quantity;
        private final TextField unitCost;
        private final TextField discount;
        private final TextField taxRate;
        private final TextField batchNumber;
        private final DatePicker expiryDate;
        private HBox row;
        private LineEditor(ComboBox<ProductInfo> product, TextField quantity, TextField unitCost,
                TextField discount, TextField taxRate, TextField batchNumber, DatePicker expiryDate) {
            this.product = product; this.quantity = quantity; this.unitCost = unitCost;
            this.discount = discount; this.taxRate = taxRate;
            this.batchNumber = batchNumber; this.expiryDate = expiryDate;
        }
        private ComboBox<ProductInfo> product() { return product; }
        private TextField quantity() { return quantity; }
        private TextField unitCost() { return unitCost; }
        private TextField discount() { return discount; }
        private TextField taxRate() { return taxRate; }
        private TextField batchNumber() { return batchNumber; }
        private DatePicker expiryDate() { return expiryDate; }
        private HBox row() { return row; }
        private void setRow(HBox row) { this.row = row; }
    }
}
