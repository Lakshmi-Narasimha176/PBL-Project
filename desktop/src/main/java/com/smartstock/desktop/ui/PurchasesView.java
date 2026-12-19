package com.smartstock.desktop.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartstock.desktop.api.BackendApi;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import com.smartstock.desktop.purchases.InvoiceOcrService;

/** Purchase list, details, status, receiving and payment. All figures come from the backend. */
public class PurchasesView extends VBox {
    private final BackendApi api;
    private final TextField search = new TextField();
    private final ComboBox<String> filter = new ComboBox<>();
    private final ListView<JsonNode> list = new ListView<>();
    private final VBox details = new VBox(8);
    private final Label message = new Label();
    private final ComboBox<String> paid = new ComboBox<>();
    private int page;
    private boolean busy;
    private String messageAfterLoad;
    private record InvoiceReviewData(com.smartstock.desktop.purchases.InvoiceOcrExtraction extraction,
            List<com.smartstock.desktop.api.SupplierInfo> suppliers,
            List<com.smartstock.desktop.api.ProductInfo> products) { }

    public PurchasesView(BackendApi api) {
        super(12);
        this.api = api;
        setId("desktop-purchases-root");
        setPadding(new Insets(24));
        search.setPromptText("Search invoice or supplier");
        search.setOnAction(e -> load(0));
        filter.getItems().addAll("ALL", "DRAFT", "ORDERED", "PARTIALLY_RECEIVED", "RECEIVED", "CANCELLED");
        filter.setValue("ALL");
        filter.setOnAction(e -> load(0));
        paid.getItems().addAll("ANY PAYMENT", "UNPAID", "PARTIAL", "PAID");
        paid.setValue("ANY PAYMENT");
        paid.setOnAction(e -> load(0));
        list.setPlaceholder(new Label("No purchases found."));
        list.setCellFactory(v -> new ListCell<>() {
            @Override
            protected void updateItem(JsonNode p, boolean empty) {
                super.updateItem(p, empty);
                setText(empty || p == null ? null : p.path("supplierName").asText() + "  |  "
                        + p.path("invoiceNumber").asText("No invoice") + "  |  ₹" + p.path("totalAmount").asText()
                        + "  |  " + p.path("status").asText() + "  |  " + p.path("paymentStatus").asText());
            }
        });
        list.getSelectionModel().selectedItemProperty().addListener((o, was, now) -> {
            if (now != null) {
                call("GET", "/" + now.path("id").asLong(), null, this::show);
            }
        });
        HBox bar = new HBox(8, button("New purchase", () -> edit(null)),
                button("Create from invoice OCR", this::startInvoiceOcr), search, filter, paid, button("Refresh", () -> load(page)),
                button("Previous", () -> load(Math.max(0, page - 1))), button("Next", () -> load(page + 1)));
        ScrollPane scroll = new ScrollPane(details);
        scroll.setFitToWidth(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        getChildren().addAll(new Label("Purchases"), bar, message, list, scroll);
        load(0);
    }

    private void startInvoiceOcr() {
        Window owner = getScene() == null ? null : getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Select supplier invoice");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PDF invoices", "*.pdf"),
                new FileChooser.ExtensionFilter("Image invoices", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif",
                        "*.tif", "*.tiff", "*.webp", "*.psd", "*.ppm", "*.pgm", "*.pnm", "*.tga"),
                new FileChooser.ExtensionFilter("All files (supported images and PDF)", "*.*"));
        java.io.File chosen = chooser.showOpenDialog(owner);
        if (chosen == null) return;
        java.nio.file.Path file = chosen.toPath();
        message.setText("Loading suppliers and products for invoice review…");
        setDisable(true);
        api.listSuppliers().thenCombine(api.listProducts(""), (suppliers, products) ->
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return new InvoiceReviewData(new InvoiceOcrService().extract(file), suppliers, products);
                    } catch (java.io.IOException error) {
                        throw new java.util.concurrent.CompletionException(error);
                    }
                })).thenCompose(java.util.function.Function.identity()).whenComplete((result, error) -> Platform.runLater(() -> {
            setDisable(false);
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                message.setText("Could not prepare invoice OCR: " + cause.getMessage());
                return;
            }
            details.getChildren().setAll(new InvoiceOcrReviewView(api, file,
                    result.extraction(), result.suppliers(), result.products(), outcome -> {
                        messageAfterLoad = outcome;
                        load(0);
                    }));
        }));
    }

    private void attachInvoice(long purchaseId) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Attach invoice document");
        chooser.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("PDF invoices", "*.pdf"),
                new FileChooser.ExtensionFilter("Image invoices", "*.png", "*.jpg", "*.jpeg", "*.bmp", "*.gif",
                        "*.tif", "*.tiff", "*.webp", "*.psd", "*.ppm", "*.pgm", "*.pnm", "*.tga"),
                new FileChooser.ExtensionFilter("All files", "*.*"));
        java.io.File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
        if (chosen == null) return;
        message.setText("Attaching invoice securely…");
        setDisable(true);
        CompletableFuture.supplyAsync(() -> {
            try { return new InvoiceOcrService().prepareUpload(chosen.toPath()); }
            catch (java.io.IOException error) { throw new java.util.concurrent.CompletionException(error); }
        }).thenCompose(upload -> api.uploadPurchaseInvoice(purchaseId, upload)
                .whenComplete((ignored, error) -> {
                    if (!upload.equals(chosen.toPath())) {
                        try { java.nio.file.Files.deleteIfExists(upload); }
                        catch (java.io.IOException ignoredDeleteError) { }
                    }
                })).whenComplete((result, error) -> Platform.runLater(() -> {
            setDisable(false);
            if (error != null) {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                message.setText("Invoice was not attached: " + cause.getMessage());
                return;
            }
            message.setText("Invoice attached and stored securely.");
            api.purchases("GET", "/" + purchaseId, null).thenAccept(updated -> Platform.runLater(() -> show(updated)));
        }));
    }

    private void load(int target) {
        String query = "?size=20&page=" + target + "&search="
                + URLEncoder.encode(search.getText().trim(), StandardCharsets.UTF_8)
                + ("ALL".equals(filter.getValue()) ? "" : "&status=" + filter.getValue())
                + ("ANY PAYMENT".equals(paid.getValue()) ? "" : "&paymentStatus=" + paid.getValue());
        call("GET", query, null, result -> {
            if (target > 0 && result.path("content").isEmpty()) {
                message.setText("No more purchases.");
                return;
            }
            page = target;
            message.setText(messageAfterLoad == null ? "" : messageAfterLoad);
            messageAfterLoad = null;
            details.getChildren().clear();
            List<JsonNode> rows = new ArrayList<>();
            result.path("content").forEach(rows::add);
            list.getItems().setAll(rows);
        });
    }

    private void show(JsonNode p) {
        details.getChildren().clear();
        String id = "/" + p.path("id").asLong();
        String status = p.path("status").asText();
        boolean receivable = status.equals("ORDERED") || status.equals("PARTIALLY_RECEIVED");
        details.getChildren().add(new Label(p.path("supplierName").asText() + " · " + status
                + "\nSubtotal ₹" + p.path("subtotal").asText() + " · Discount ₹" + p.path("discountAmount").asText()
                + " · Tax ₹" + p.path("taxAmount").asText() + " · Charges ₹" + p.path("additionalCharges").asText()
                + " · Total ₹" + p.path("totalAmount").asText()));
        if (!p.path("invoiceDocumentAttached").asBoolean()) {
            details.getChildren().add(button("Attach invoice document", () -> attachInvoice(p.path("id").asLong())));
        }
        List<TextField> totals = new ArrayList<>();
        List<TextField> batchNumbers = new ArrayList<>();
        List<DatePicker> expiryDates = new ArrayList<>();
        for (JsonNode item : p.path("items")) {
            TextField total = new TextField(item.path("receivedQuantity").asText());
            total.setId("purchase-receive-quantity-" + item.path("id").asLong());
            total.setDisable(!receivable);
            totals.add(total);
            TextField batchNumber = new TextField(item.path("suggestedBatchNumber").asText(""));
            batchNumber.setId("purchase-receive-batch-" + item.path("id").asLong());
            batchNumber.setPromptText("Batch (optional)");
            batchNumber.setDisable(!receivable);
            batchNumbers.add(batchNumber);
            DatePicker expiryDate = new DatePicker();
            if (!item.path("suggestedExpiryDate").asText("").isBlank()) {
                try { expiryDate.setValue(LocalDate.parse(item.path("suggestedExpiryDate").asText())); }
                catch (java.time.format.DateTimeParseException ignored) { }
            }
            expiryDate.setId("purchase-receive-expiry-" + item.path("id").asLong());
            expiryDate.setPromptText("Expiry (optional)");
            expiryDate.setDisable(!receivable);
            expiryDates.add(expiryDate);
            details.getChildren().add(new HBox(8, new Label(item.path("productName").asText() + ": ordered "
                    + item.path("quantity").asText() + " " + item.path("unit").asText() + ", total received"),
                    total, batchNumber, expiryDate));
        }
        if (status.equals("DRAFT")) {
            details.getChildren().add(button("Edit draft", () -> edit(p)));
            details.getChildren().add(button("Mark as ordered", () -> change("POST", id + "/order", null)));
        }
        if (receivable) {
            details.getChildren().add(button("Receive stock", () -> {
                List<Map<String, Object>> items = new ArrayList<>();
                try {
                    for (int i = 0; i < totals.size(); i++) {
                        Map<String, Object> receiptItem = new LinkedHashMap<>();
                        receiptItem.put("purchaseItemId", p.path("items").get(i).path("id").asLong());
                        receiptItem.put("receivedQuantity", new BigDecimal(totals.get(i).getText().trim()));
                        String batchNumber = batchNumbers.get(i).getText().trim();
                        LocalDate expiryDate = expiryDates.get(i).getValue();
                        if (!batchNumber.isEmpty()) receiptItem.put("batchNumber", batchNumber);
                        if (expiryDate != null) receiptItem.put("expiryDate", expiryDate.toString());
                        items.add(receiptItem);
                    }
                } catch (NumberFormatException e) {
                    message.setText("Enter valid received quantities.");
                    return;
                }
                if (confirm("Record this receipt? Stock will be updated.")) {
                    change("POST", id + "/receive", Map.of("items", items));
                }
            }));
        }
        if (status.equals("DRAFT") || status.equals("ORDERED")) {
            details.getChildren().add(button("Cancel purchase", () -> {
                if (confirm("Cancel this purchase?")) {
                    change("POST", id + "/cancel", null);
                }
            }));
        }
        ComboBox<String> payment = new ComboBox<>();
        payment.getItems().addAll("UNPAID", "PARTIAL", "PAID");
        payment.setValue(p.path("paymentStatus").asText());
        TextField method = new TextField(p.path("paymentMethod").asText(""));
        method.setPromptText("Payment method");
        details.getChildren().add(new HBox(8, payment, method, button("Save payment", () ->
                change("PATCH", id + "/payment",
                        Map.of("paymentStatus", payment.getValue(), "paymentMethod", method.getText().trim())))));
    }

    private void edit(JsonNode existing) {
        message.setText("Loading suppliers and products…");
        api.listSuppliers().thenCombine(api.listProducts(""), (suppliers, products) -> {
            Platform.runLater(() -> {
                message.setText("");
                details.getChildren().setAll(new PurchaseForm(existing, suppliers, products, body -> {
                    if (existing == null) {
                        change("POST", "", body);
                    } else {
                        change("PUT", "/" + existing.path("id").asLong(), body);
                    }
                }));
            });
            return null;
        }).exceptionally(error -> {
            Platform.runLater(() -> message.setText("Could not load suppliers and products. Try again."));
            return null;
        });
    }

    private void change(String method, String suffix, Object body) {
        call(method, suffix, body, updated -> load(page));
    }

    private void call(String method, String suffix, Object body, Consumer<JsonNode> done) {
        if (busy) {
            return;
        }
        busy = true;
        setDisable(true);
        message.setText("Loading…");
        CompletableFuture<JsonNode> request = api.purchases(method, suffix, body);
        request.whenComplete((result, error) -> Platform.runLater(() -> {
            busy = false;
            setDisable(false);
            if (error == null) {
                message.setText("");
                done.accept(result);
            } else {
                Throwable cause = error.getCause() == null ? error : error.getCause();
                message.setText(cause.getMessage() + " Press Refresh before trying again.");
            }
        }));
    }

    private static Button button(String text, Runnable action) {
        Button button = new Button(text);
        button.setOnAction(e -> action.run());
        return button;
    }

    private static boolean confirm(String question) {
        return new Alert(Alert.AlertType.CONFIRMATION, question).showAndWait()
                .filter(ButtonType.OK::equals).isPresent();
    }
}
