package com.smartstock.desktop.ui;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.PurchaseInfo;
import com.smartstock.desktop.api.PurchasePage;
import com.smartstock.desktop.api.PurchaseRequest;
import com.smartstock.desktop.api.ReceivePurchaseRequest;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.api.UpdatePurchasePaymentRequest;

import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.PropertyValueFactory;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

public final class PurchaseManagementView extends BorderPane {
    private static final int PAGE_SIZE = 20;
    private static final List<String> STATUSES = List.of("DRAFT", "ORDERED", "PARTIALLY_RECEIVED", "RECEIVED", "CANCELLED");
    private static final List<String> PAYMENT_STATUSES = List.of("UNPAID", "PARTIAL", "PAID");

    private final BackendApi api;
    private final TableView<PurchasePage.Summary> table = new TableView<>();
    private final TextField search = new TextField();
    private final ComboBox<String> status = filterBox("All statuses", STATUSES);
    private final ComboBox<String> paymentStatus = filterBox("All payments", PAYMENT_STATUSES);
    private final ComboBox<String> sort = filterBox("Newest first", List.of("date_desc", "date_asc", "amount_desc", "amount_asc"));
    private final Label state = new Label("Loading purchases…");
    private final Label pageLabel = new Label("Page 1");
    private final Button refresh = new Button("Refresh");
    private final Button previous = new Button("Previous");
    private final Button next = new Button("Next");
    private int pageIndex;
    private int totalPages;
    private boolean loading;
    private boolean reloadQueued;

    public PurchaseManagementView(BackendApi api) {
        this.api = api;
        getStyleClass().add("purchase-workspace");
        setId("purchase-root");
        setPadding(new Insets(30, 36, 36, 36));
        setTop(createHeader());
        setCenter(createTable());
        setBottom(createFooter());
        search.setPromptText("Invoice, supplier, purchase ID");
        search.setId("purchase-search");
        search.textProperty().addListener((observable, oldValue, newValue) -> {
            pageIndex = 0;
            loadPurchases();
        });
        status.setOnAction(event -> { pageIndex = 0; loadPurchases(); });
        paymentStatus.setOnAction(event -> { pageIndex = 0; loadPurchases(); });
        sort.setOnAction(event -> { pageIndex = 0; loadPurchases(); });
        refresh.setOnAction(event -> loadPurchases());
        previous.setOnAction(event -> { if (pageIndex > 0) { pageIndex--; loadPurchases(); } });
        next.setOnAction(event -> { if (pageIndex + 1 < totalPages) { pageIndex++; loadPurchases(); } });
        loadPurchases();
    }

    private HBox createHeader() {
        Label title = new Label("Purchase management");
        title.getStyleClass().add("page-heading");
        Button create = new Button("New purchase");
        create.setId("purchase-create-button");
        create.setOnAction(event -> openEditor(null));
        HBox filters = new HBox(8, search, status, paymentStatus, sort, refresh, create);
        HBox.setHgrow(search, Priority.ALWAYS);
        VBox header = new VBox(14, title, filters, state);
        header.setPadding(new Insets(0, 0, 16, 0));
        return new HBox(header);
    }

    private TableView<PurchasePage.Summary> createTable() {
        table.setId("purchase-table");
        TableColumn<PurchasePage.Summary, Long> id = new TableColumn<>("Purchase");
        id.setCellValueFactory(new PropertyValueFactory<>("id"));
        TableColumn<PurchasePage.Summary, String> supplier = new TableColumn<>("Supplier / invoice");
        supplier.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(
                value(cell.getValue().supplierName()) + " · " + value(cell.getValue().invoiceNumber())));
        TableColumn<PurchasePage.Summary, Instant> date = new TableColumn<>("Date");
        date.setCellValueFactory(new PropertyValueFactory<>("purchasedAt"));
        date.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(Instant item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
                        .withZone(ZoneId.systemDefault()).format(item));
            }
        });
        TableColumn<PurchasePage.Summary, BigDecimal> amount = new TableColumn<>("Amount");
        amount.setCellValueFactory(new PropertyValueFactory<>("totalAmount"));
        amount.setCellFactory(column -> new javafx.scene.control.TableCell<>() {
            @Override protected void updateItem(BigDecimal item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : "₹" + item.toPlainString());
            }
        });
        TableColumn<PurchasePage.Summary, String> payment = new TableColumn<>("Payment");
        payment.setCellValueFactory(new PropertyValueFactory<>("paymentStatus"));
        TableColumn<PurchasePage.Summary, String> receiving = new TableColumn<>("Receiving");
        receiving.setCellValueFactory(new PropertyValueFactory<>("status"));
        table.getColumns().setAll(List.of(id, supplier, date, amount, payment, receiving));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No purchases match these filters."));
        table.setRowFactory(view -> {
            javafx.scene.control.TableRow<PurchasePage.Summary> row = new javafx.scene.control.TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) openDetails(row.getItem().id());
            });
            return row;
        });
        return table;
    }

    private HBox createFooter() {
        previous.setDisable(true);
        next.setDisable(true);
        HBox footer = new HBox(10, previous, pageLabel, next);
        footer.setPadding(new Insets(14, 0, 0, 0));
        footer.setAlignment(javafx.geometry.Pos.CENTER_RIGHT);
        return footer;
    }

    private void loadPurchases() {
        if (loading) {
            reloadQueued = true;
            return;
        }
        loading = true;
        refresh.setDisable(true);
        state.setText("Loading purchases…");
        String selectedStatus = selectedFilter(status);
        String selectedPayment = selectedFilter(paymentStatus);
        String selectedSort = sort.getValue() == null ? "date_desc" : sort.getValue();
        api.listPurchases(search.getText(), selectedStatus, selectedPayment, pageIndex, PAGE_SIZE, selectedSort)
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    loading = false;
                    refresh.setDisable(false);
                    if (failure != null || result == null) {
                        table.getItems().clear();
                        totalPages = 0;
                        state.setText("Purchases unavailable: " + describe(failure));
                    } else {
                        table.setItems(FXCollections.observableArrayList(result.content()));
                        totalPages = result.totalPages();
                        state.setText(result.totalElements() == 0 ? "No purchase records" : result.totalElements() + " purchase record(s)");
                    }
                    pageLabel.setText("Page " + (pageIndex + 1) + " of " + Math.max(totalPages, 1));
                    previous.setDisable(loading || pageIndex == 0);
                    next.setDisable(loading || pageIndex + 1 >= totalPages);
                    if (reloadQueued) {
                        reloadQueued = false;
                        loadPurchases();
                    }
                }));
    }

    private void openEditor(PurchaseInfo existing) {
        state.setText("Loading suppliers and products…");
        api.listSuppliers().thenCombine(api.listProducts(null), (suppliers, products) -> new Object[] {suppliers, products})
                .whenComplete((result, failure) -> Platform.runLater(() -> {
                    if (failure != null) {
                        state.setText("Could not load purchase options: " + describe(failure));
                        return;
                    }
                    @SuppressWarnings("unchecked")
                    List<SupplierInfo> suppliers = (List<SupplierInfo>) result[0];
                    @SuppressWarnings("unchecked")
                    List<ProductInfo> products = (List<ProductInfo>) result[1];
                        showEditor(existing, suppliers.stream()
                            .filter(item -> item.active() || (existing != null && item.id().equals(existing.supplierId())))
                            .toList(),
                            products.stream().filter(ProductInfo::active).toList());
                }));
    }

    private void showEditor(PurchaseInfo existing, List<SupplierInfo> suppliers, List<ProductInfo> products) {
        Dialog<PurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle(existing == null ? "New purchase" : "Edit draft purchase");
        ButtonType saveType = new ButtonType("Save draft", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        ComboBox<SupplierInfo> supplier = new ComboBox<>(FXCollections.observableArrayList(suppliers));
        supplier.setConverter(new StringConverter<>() {
            @Override public String toString(SupplierInfo value) { return value == null ? "No supplier" : value.name(); }
            @Override public SupplierInfo fromString(String value) { return null; }
        });
        TextField invoice = new TextField(existing == null ? "" : value(existing.invoiceNumber()));
        DatePicker invoiceDate = new DatePicker(existing == null ? null : existing.invoiceDate());
        TextField purchaseDate = new TextField(existing == null ? LocalDateTime.now().withNano(0).toString()
                : LocalDateTime.ofInstant(existing.purchasedAt(), ZoneId.systemDefault()).withNano(0).toString());
        ComboBox<String> payment = new ComboBox<>(FXCollections.observableArrayList(PAYMENT_STATUSES));
        payment.setValue(existing == null ? "UNPAID" : existing.paymentStatus());
        TextField method = new TextField(existing == null ? "" : value(existing.paymentMethod()));
        TextField charges = new TextField(existing == null ? "0" : existing.additionalCharges().toPlainString());
        TextArea notes = new TextArea(existing == null ? "" : value(existing.notes()));
        notes.setPrefRowCount(2);
        if (existing != null && existing.supplierId() != null) {
            suppliers.stream().filter(item -> item.id().equals(existing.supplierId())).findFirst().ifPresent(supplier::setValue);
        }

        VBox lines = new VBox(6);
        List<PurchaseLineForm> lineForms = new ArrayList<>();
        Runnable addLine = () -> {
            PurchaseLineForm line = new PurchaseLineForm(products);
            lineForms.add(line);
            lines.getChildren().add(line.root());
        };
        if (existing == null || existing.items() == null || existing.items().isEmpty()) {
            addLine.run();
        } else {
            existing.items().forEach(item -> {
                addLine.run();
                lineForms.getLast().set(item);
            });
        }
        Button addItem = new Button("Add product line");
        addItem.setOnAction(event -> addLine.run());

        GridPane fields = new GridPane();
        fields.setHgap(8);
        fields.setVgap(8);
        fields.addRow(0, new Label("Purchase date (yyyy-MM-ddTHH:mm)"), purchaseDate);
        fields.addRow(1, new Label("Supplier"), supplier);
        fields.addRow(2, new Label("Invoice number"), invoice);
        fields.addRow(3, new Label("Invoice date"), invoiceDate);
        fields.addRow(4, new Label("Payment status"), payment);
        fields.addRow(5, new Label("Payment method"), method);
        fields.addRow(6, new Label("Additional charges"), charges);
        fields.addRow(7, new Label("Notes"), notes);
        VBox content = new VBox(10, fields, new Label("Products"), lines, addItem);
        content.setPadding(new Insets(12));
        javafx.scene.control.ScrollPane scroll = new javafx.scene.control.ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(450);
        dialog.getDialogPane().setContent(scroll);
        Label validation = new Label();
        validation.setStyle("-fx-text-fill: #a75434;");
        content.getChildren().add(validation);
        Supplier<PurchaseRequest> buildRequest = () -> {
            List<PurchaseRequest.Item> items = lineForms.stream().map(PurchaseLineForm::build).toList();
            if (items.isEmpty()) throw new IllegalArgumentException("Add at least one product.");
            if (items.stream().map(PurchaseRequest.Item::productId).distinct().count() != items.size()) {
                throw new IllegalArgumentException("Each product can appear only once per purchase.");
            }
            LocalDateTime date = LocalDateTime.parse(purchaseDate.getText().trim());
            return new PurchaseRequest(supplier.getValue() == null ? null : supplier.getValue().id(),
                    date.atZone(ZoneId.systemDefault()).toInstant(), blankToNull(invoice.getText()),
                    invoiceDate.getValue(), payment.getValue(), blankToNull(method.getText()),
                    blankToNull(notes.getText()), decimal(charges.getText()), items);
        };
        Button saveButton = (Button) dialog.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                buildRequest.get();
                validation.setText("");
            } catch (RuntimeException error) {
                validation.setText("Check purchase date, line values, and additional charges.");
                event.consume();
            }
        });
        dialog.setResultConverter(button -> {
            if (button != saveType) return null;
            return buildRequest.get();
        });
        dialog.showAndWait().ifPresent(request -> {
            state.setText("Saving purchase draft…");
            var save = existing == null ? api.createPurchase(request) : api.updatePurchase(existing.id(), request);
            save.whenComplete((saved, failure) -> Platform.runLater(() -> {
                if (failure != null) state.setText("Purchase could not be saved: " + describe(failure));
                else { state.setText("Purchase #" + saved.id() + " saved as draft"); loadPurchases(); openDetails(saved.id()); }
            }));
        });
    }

    private void openDetails(Long id) {
        state.setText("Loading purchase details…");
        api.getPurchase(id).whenComplete((purchase, failure) -> Platform.runLater(() -> {
            if (failure != null) { state.setText("Purchase details unavailable: " + describe(failure)); return; }
            showDetails(purchase);
        }));
    }

    private void showDetails(PurchaseInfo purchase) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Purchase #" + purchase.id());
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox content = new VBox(8,
                new Label("Supplier: " + value(purchase.supplierName())),
                new Label("Invoice: " + value(purchase.invoiceNumber())),
                new Label("Status: " + purchase.status() + " · Payment: " + purchase.paymentStatus()),
                new Label("Subtotal ₹" + purchase.subtotal() + " · Discount ₹" + purchase.discountAmount()
                        + " · Tax ₹" + purchase.taxAmount() + " · Charges ₹" + purchase.additionalCharges()),
                new Label("Total ₹" + purchase.totalAmount()));
        TableView<PurchaseInfo.Item> items = new TableView<>(FXCollections.observableArrayList(purchase.items()));
        items.setPrefHeight(190);
        addItemColumn(items, "Product", "productName");
        addItemColumn(items, "Ordered", "quantity");
        addItemColumn(items, "Received", "receivedQuantity");
        addItemColumn(items, "Remaining", "remainingQuantity");
        addItemColumn(items, "Unit cost", "unitCost");
        addItemColumn(items, "Line total", "lineTotal");
        HBox actions = new HBox(8);
        if ("DRAFT".equals(purchase.status())) {
            Button edit = new Button("Edit draft");
            edit.setOnAction(event -> { dialog.close(); openEditor(purchase); });
            Button order = new Button("Mark ordered");
            order.setOnAction(event -> confirmAction("Mark as ordered?", () -> api.orderPurchase(purchase.id()), dialog));
            actions.getChildren().addAll(edit, order);
        }
        if (List.of("ORDERED", "PARTIALLY_RECEIVED").contains(purchase.status())) {
            Button receive = new Button("Receive stock");
            receive.setOnAction(event -> openReceive(purchase, dialog));
            actions.getChildren().add(receive);
        }
        if (!"CANCELLED".equals(purchase.status())) {
            Button payment = new Button("Update payment");
            payment.setOnAction(event -> openPayment(purchase, dialog));
            actions.getChildren().add(payment);
        }
        if (List.of("DRAFT", "ORDERED").contains(purchase.status())) {
            Button cancel = new Button("Cancel purchase");
            cancel.setOnAction(event -> confirmAction("Cancel this purchase? This cannot be undone.",
                    () -> api.cancelPurchase(purchase.id()), dialog));
            actions.getChildren().add(cancel);
        }
        content.getChildren().addAll(new Label("Purchase items"), items, actions);
        content.setPadding(new Insets(12));
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().setPrefWidth(850);
        dialog.showAndWait();
    }

    private void openReceive(PurchaseInfo purchase, Dialog<?> detailsDialog) {
        Dialog<ReceivePurchaseRequest> dialog = new Dialog<>();
        dialog.setTitle("Receive purchase stock");
        ButtonType confirm = new ButtonType("Confirm receipt", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(confirm, ButtonType.CANCEL);
        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        List<TextField> quantities = new ArrayList<>();
        List<TextField> batches = new ArrayList<>();
        List<DatePicker> expiries = new ArrayList<>();
        for (int index = 0; index < purchase.items().size(); index++) {
            PurchaseInfo.Item item = purchase.items().get(index);
            TextField quantity = new TextField(item.receivedQuantity().toPlainString());
            TextField batch = new TextField();
            DatePicker expiry = new DatePicker();
            quantities.add(quantity); batches.add(batch); expiries.add(expiry);
            grid.addRow(index, new Label(item.productName() + " (" + item.unit() + ")"), quantity, batch, expiry);
        }
        Label validation = new Label();
        validation.setStyle("-fx-text-fill: #a75434;");
        grid.add(validation, 0, purchase.items().size());
        dialog.getDialogPane().setContent(grid);
        Supplier<ReceivePurchaseRequest> buildRequest = () -> {
            List<ReceivePurchaseRequest.Item> received = new ArrayList<>();
            for (int index = 0; index < purchase.items().size(); index++) {
                PurchaseInfo.Item item = purchase.items().get(index);
                BigDecimal quantity = decimal(quantities.get(index).getText());
                if (quantity.compareTo(item.receivedQuantity()) < 0 || quantity.compareTo(item.quantity()) > 0) {
                    throw new IllegalArgumentException("Received quantity is outside the remaining range.");
                }
                received.add(new ReceivePurchaseRequest.Item(item.id(), quantity,
                        blankToNull(batches.get(index).getText()), expiries.get(index).getValue()));
            }
            return new ReceivePurchaseRequest(received);
        };
        Button confirmButton = (Button) dialog.getDialogPane().lookupButton(confirm);
        confirmButton.addEventFilter(javafx.event.ActionEvent.ACTION, event -> {
            try {
                buildRequest.get();
                validation.setText("");
            } catch (RuntimeException error) {
                validation.setText("Each received quantity must be between already received and ordered quantity.");
                event.consume();
            }
        });
        dialog.setResultConverter(button -> {
            return button == confirm ? buildRequest.get() : null;
        });
        dialog.showAndWait().ifPresent(request -> runAction("Recording receipt…",
                () -> api.receivePurchase(purchase.id(), request), detailsDialog));
    }

    private void openPayment(PurchaseInfo purchase, Dialog<?> detailsDialog) {
        Dialog<UpdatePurchasePaymentRequest> dialog = new Dialog<>();
        dialog.setTitle("Update payment status");
        ButtonType save = new ButtonType("Save payment status", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        ComboBox<String> payment = new ComboBox<>(FXCollections.observableArrayList(PAYMENT_STATUSES));
        payment.setValue(purchase.paymentStatus());
        TextField method = new TextField(value(purchase.paymentMethod()));
        GridPane fields = new GridPane();
        fields.setHgap(8); fields.setVgap(8);
        fields.addRow(0, new Label("Status"), payment);
        fields.addRow(1, new Label("Method"), method);
        dialog.getDialogPane().setContent(fields);
        dialog.setResultConverter(button -> button == save
                ? new UpdatePurchasePaymentRequest(payment.getValue(), blankToNull(method.getText())) : null);
        dialog.showAndWait().ifPresent(request -> runAction("Updating payment…",
                () -> api.updatePurchasePayment(purchase.id(), request), detailsDialog));
    }

    private void confirmAction(String message, Supplier<java.util.concurrent.CompletableFuture<PurchaseInfo>> action,
            Dialog<?> detailsDialog) {
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.CANCEL, ButtonType.OK);
        confirmation.showAndWait().filter(button -> button == ButtonType.OK)
            .ifPresent(button -> runAction("Updating purchase…", action, detailsDialog));
    }

        private void runAction(String message,
            Supplier<java.util.concurrent.CompletableFuture<PurchaseInfo>> action, Dialog<?> detailsDialog) {
        state.setText(message);
        action.get().whenComplete((updated, failure) -> Platform.runLater(() -> {
            if (failure != null) state.setText("Purchase action failed: " + describe(failure));
            else {
                detailsDialog.close();
                state.setText("Purchase #" + updated.id() + " updated");
                loadPurchases();
                showDetails(updated);
            }
        }));
    }

    private static void addItemColumn(TableView<PurchaseInfo.Item> table, String title, String property) {
        TableColumn<PurchaseInfo.Item, Object> column = new TableColumn<>(title);
        column.setCellValueFactory(new PropertyValueFactory<>(property));
        table.getColumns().add(column);
    }

    private static ComboBox<String> filterBox(String prompt, List<String> options) {
        ComboBox<String> box = new ComboBox<>();
        box.getItems().addAll(options);
        box.setPromptText(prompt);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(String value) {
                if (value == null) return prompt;
                return value.replace('_', ' ').toLowerCase(java.util.Locale.ROOT);
            }
            @Override public String fromString(String value) { return value; }
        });
        return box;
    }

    private static String selectedFilter(ComboBox<String> box) {
        return box.getValue() == null || box.getValue().isBlank() ? null : box.getValue();
    }

    private static String blankToNull(String text) { return text == null || text.isBlank() ? null : text.trim(); }
    private static String value(String text) { return text == null || text.isBlank() ? "—" : text; }
    private static BigDecimal decimal(String text) {
        BigDecimal value = new BigDecimal(text.trim());
        if (value.signum() < 0) throw new IllegalArgumentException("Values must not be negative.");
        return value;
    }
    private static String describe(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        return cause == null || cause.getMessage() == null ? "The backend request could not be completed." : cause.getMessage();
    }

    private static final class PurchaseLineForm {
        private final ComboBox<ProductInfo> product = new ComboBox<>();
        private final TextField quantity = new TextField("1");
        private final TextField unitCost = new TextField("0");
        private final TextField discount = new TextField("0");
        private final TextField taxRate = new TextField("0");
        private final HBox row;

        private PurchaseLineForm(List<ProductInfo> products) {
            product.setItems(FXCollections.observableArrayList(products));
            product.setConverter(new StringConverter<>() {
                @Override public String toString(ProductInfo value) { return value == null ? "Select product" : value.name() + " · " + value.unit(); }
                @Override public ProductInfo fromString(String value) { return null; }
            });
            product.setOnAction(event -> {
                ProductInfo selected = product.getValue();
                if (selected != null && selected.purchasePrice() != null) unitCost.setText(selected.purchasePrice().toPlainString());
            });
            row = new HBox(6, product, quantity, unitCost, discount, taxRate);
            product.setPrefWidth(220);
            quantity.setPromptText("Quantity"); unitCost.setPromptText("Unit cost");
            discount.setPromptText("Discount"); taxRate.setPromptText("Tax %");
            for (TextField field : List.of(quantity, unitCost, discount, taxRate)) field.setPrefWidth(90);
        }

        private HBox root() { return row; }
        private void set(PurchaseInfo.Item item) {
            product.getItems().stream().filter(value -> value.id().equals(item.productId())).findFirst().ifPresent(product::setValue);
            quantity.setText(item.quantity().toPlainString()); unitCost.setText(item.unitCost().toPlainString());
            discount.setText(item.discountAmount().toPlainString()); taxRate.setText(item.taxRate().toPlainString());
        }
        private PurchaseRequest.Item build() {
            if (product.getValue() == null) throw new IllegalArgumentException("Select a product.");
            BigDecimal count = decimal(quantity.getText());
            if (count.signum() == 0) throw new IllegalArgumentException("Quantity must be positive.");
            return new PurchaseRequest.Item(product.getValue().id(), count, decimal(unitCost.getText()),
                    decimal(discount.getText()), decimal(taxRate.getText()));
        }
    }
}