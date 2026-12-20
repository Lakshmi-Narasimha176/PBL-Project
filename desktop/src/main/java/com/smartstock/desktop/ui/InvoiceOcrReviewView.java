package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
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
    private final List<ProductInfo> catalogue = new ArrayList<>();
    private final Button confirm = new Button("Confirm and create purchase draft");

    InvoiceOcrReviewView(BackendApi api, Path file, InvoiceOcrExtraction extraction,
            List<SupplierInfo> suppliers, List<ProductInfo> products, Consumer<String> completed) {
        super(10);
        this.api = api;
        this.file = file;
        this.completed = completed;
        catalogue.addAll(products);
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
        product.getItems().setAll(catalogue.stream().filter(ProductInfo::active).toList());
        product.setConverter(converter(ProductInfo::name));
        product.setPromptText("Match product (required)");
        TextField quantity = new TextField(suggestion == null ? "1" : suggestion.quantity().toPlainString());
        quantity.setId("invoice-ocr-quantity-" + (editors.size() + 1));
        quantity.setPromptText("Quantity");
        TextField unitCost = new TextField(suggestion == null ? "0" : suggestion.unitCost().toPlainString());
        unitCost.setId("invoice-ocr-unit-cost-" + (editors.size() + 1));
        unitCost.setPromptText("Unit price");
        TextField discount = new TextField(suggestion == null ? "0" : suggestion.discountAmount().toPlainString());
        TextField tax = new TextField(suggestion == null ? "0" : suggestion.taxRate().toPlainString());
        discount.setPromptText("Discount amount"); tax.setPromptText("Tax %");
        discount.setPrefWidth(95); tax.setPrefWidth(75);
        Label source = new Label(suggestion == null ? "Manual" : "OCR: " + suggestion.productName());
        if (suggestion != null) {
            String wanted = normalize(suggestion.productName());
            List<ProductInfo> exact = catalogue.stream().filter(ProductInfo::active)
                    .filter(candidate -> normalize(candidate.name()).equals(wanted)
                            || (candidate.sku() != null && normalize(candidate.sku()).equals(wanted))).toList();
            if (exact.size() == 1) product.setValue(exact.getFirst());
        }
        TextField batch = new TextField(suggestion == null ? "" : value(suggestion.batchNumber()));
        batch.setPromptText("Lot");
        DatePicker expiry = new DatePicker(suggestion == null ? null : suggestion.expiryDate());
        expiry.setPromptText("Expiry");
        LineEditor editor = new LineEditor(product, quantity, unitCost, discount, tax, batch, expiry);
        editors.add(editor);
        Button remove = new Button("Remove");
        remove.setOnAction(event -> { editors.remove(editor); lines.getChildren().remove(editor.row()); });
        Button create = new Button("Propose new product");
        create.setOnAction(event -> proposeProduct(product, suggestion, unitCost));
        HBox row = new HBox(8, source, product, quantity, unitCost, discount, tax, batch, expiry, create, remove);
        row.setId("invoice-ocr-line-" + editors.size());
        editor.setRow(row);
        HBox.setHgrow(product, Priority.ALWAYS);
        lines.getChildren().add(row);
    }

    private void proposeProduct(ComboBox<ProductInfo> selected, InvoiceOcrExtraction.Line suggestion, TextField cost) {
        Dialog<com.smartstock.desktop.api.CreateProductRequest> dialog = new Dialog<>();
        dialog.setTitle("Review new catalogue product");
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        TextField name = new TextField(suggestion == null ? "" : suggestion.productName());
        TextField unit = new TextField("each");
        TextField sku = new TextField();
        TextField category = new TextField();
        TextField price = new TextField(cost.getText());
        Label problem = new Label();
        GridPane fields = new GridPane();
        fields.setHgap(8); fields.setVgap(8);
        String[] labels = {"Name", "Unit", "SKU (optional)", "Category (optional)", "Purchase price"};
        TextField[] inputs = {name, unit, sku, category, price};
        for (int i = 0; i < labels.length; i++) {
            fields.add(new Label(labels[i]), 0, i);
            fields.add(inputs[i], 1, i);
        }
        fields.add(new Label("Opening stock is zero. Receive the purchase to add stock."), 0, 5, 2, 1);
        fields.add(problem, 0, 6, 2, 1);
        dialog.getDialogPane().setContent(fields);
        dialog.getDialogPane().lookupButton(ButtonType.OK).addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                if (name.getText().isBlank() || unit.getText().isBlank() || new BigDecimal(price.getText().trim()).signum() < 0)
                    throw new IllegalArgumentException();
            } catch (IllegalArgumentException invalid) {
                problem.setText("Enter a name, unit and nonnegative price.");
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == ButtonType.OK
                ? new com.smartstock.desktop.api.CreateProductRequest(name.getText().trim(),
                    sku.getText().isBlank() ? null : sku.getText().trim(),
                    category.getText().isBlank() ? null : category.getText().trim(), unit.getText().trim(),
                    new BigDecimal(price.getText().trim()), null, BigDecimal.ZERO, BigDecimal.ZERO)
                : null);
        dialog.showAndWait().ifPresent(request -> {
            setDisable(true);
            api.createProduct(request).whenComplete((created, error) -> Platform.runLater(() -> {
                setDisable(false);
                if (error != null) {
                    status.setText("Could not create product: " + error.getMessage());
                    return;
                }
                catalogue.add(created);
                for (LineEditor editor : editors) editor.product().getItems().add(created);
                selected.setValue(created);
                status.setText("Product created with zero opening stock.");
            }));
        });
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
                BigDecimal discount = new BigDecimal(editor.discount.getText().trim());
                BigDecimal tax = new BigDecimal(editor.tax.getText().trim());
                if (quantity.signum() <= 0 || cost.signum() < 0 || discount.signum() < 0 || tax.signum() < 0)
                    throw new IllegalArgumentException("Enter positive quantities and nonnegative prices, discounts and tax.");
                Map<String, Object> line = new LinkedHashMap<>(Map.of("productId", editor.product().getValue().id(), "quantity", quantity,
                        "unitCost", cost, "discountAmount", discount, "taxRate", tax));
                if (!editor.batch.getText().isBlank()) line.put("suggestedBatchNumber", editor.batch.getText().trim());
                if (editor.expiry.getValue() != null) line.put("suggestedExpiryDate", editor.expiry.getValue().toString());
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
        private final TextField tax;
        private final TextField batch;
        private final DatePicker expiry;
        private HBox row;
        private LineEditor(ComboBox<ProductInfo> product, TextField quantity, TextField unitCost, TextField discount, TextField tax, TextField batch, DatePicker expiry) {
            this.product = product; this.quantity = quantity; this.unitCost = unitCost;
            this.discount = discount; this.tax = tax;
            this.batch = batch; this.expiry = expiry;
        }
        private ComboBox<ProductInfo> product() { return product; }
        private TextField quantity() { return quantity; }
        private TextField unitCost() { return unitCost; }
        private HBox row() { return row; }
        private void setRow(HBox row) { this.row = row; }
    }
}
