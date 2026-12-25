package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.api.SupplierQuoteInfo;
import com.smartstock.desktop.api.SupplierQuoteRequest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/** Supplier-product price, availability, and lead-time quotations from the shared backend. */
public final class SupplierQuotesView extends VBox {
    private final BackendApi api;
    private final ComboBox<SupplierInfo> suppliers = new ComboBox<>();
    private final ComboBox<ProductInfo> products = new ComboBox<>();
    private final TextField unitPrice = new TextField();
    private final TextField available = new TextField();
    private final TextField leadTime = new TextField("1");
    private final DatePicker quoteDate = new DatePicker(LocalDate.now());
    private final DatePicker validUntil = new DatePicker();
    private final TableView<SupplierQuoteInfo> table = new TableView<>();
    private final Label status = new Label();

    public SupplierQuotesView(BackendApi api) {
        this.api = api;
        setSpacing(14); setPadding(new Insets(32, 40, 42, 40));
        Label heading = new Label("Supplier product quotes"); heading.getStyleClass().add("page-heading");
        Label intro = new Label("Record dated supplier prices, available quantities, and expected lead times for CAPI procurement.");
        intro.getStyleClass().add("page-description");
        status.setWrapText(true);
        table.setId("supplier-quotes-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No supplier quotes are recorded yet."));
        table.getColumns().setAll(column("Supplier", q -> q.supplierName()),
                column("Product", q -> q.productName() + " / " + q.unit()),
                column("Price", q -> "₹" + q.unitPrice()),
                column("Available", q -> q.availableQuantity() + " " + q.unit()),
                column("Lead time", q -> q.leadTimeDays() + " days"),
                column("Quote date", q -> String.valueOf(q.quoteDate())),
                column("Valid until", q -> q.validUntil() == null ? "Not specified" : q.validUntil().toString()),
                column("Status", q -> q.stale() || !q.supplierActive() ? "Stale / inactive" : "Current"),
                column("Complete deliveries", q -> q.completeDeliveryRate() == null ? "Not enough history"
                        : q.completeDeliveryRate().stripTrailingZeros().toPlainString() + "% (n="
                                + q.reliabilitySampleSize() + ")"));
        table.setPrefHeight(420); VBox.setVgrow(table, Priority.ALWAYS);
        products.valueProperty().addListener((o, old, selected) -> loadQuotes());

        suppliers.setId("quote-supplier"); products.setId("quote-product");
        unitPrice.setId("quote-unit-price"); available.setId("quote-available"); leadTime.setId("quote-lead-time");
        quoteDate.setId("quote-date"); validUntil.setId("quote-valid-until");
        GridPane form = new GridPane(); form.setHgap(10); form.setVgap(9);
        add(form, 0, "Supplier", suppliers); add(form, 1, "Product", products); add(form, 2, "Unit price (₹)", unitPrice);
        add(form, 3, "Available quantity", available); add(form, 4, "Lead time (days)", leadTime);
        add(form, 5, "Quote date", quoteDate); add(form, 6, "Valid until (optional)", validUntil);
        Button save = new Button("Save quote"); save.setOnAction(event -> save());
        Button refresh = new Button("Refresh quotes"); refresh.setOnAction(event -> loadQuotes());
        getChildren().addAll(heading, intro, new Label("Complete-delivery statistics are not on-time-delivery performance."),
                form, save, status, table, refresh);
        loadReferenceData();
    }

    private void loadReferenceData() {
        status.setText("Loading suppliers, products, and quotes…");
        api.listSuppliers().thenCombine(api.listProducts(""), (supplierRows, productRows) -> List.of(supplierRows, productRows))
                .whenComplete((rows, error) -> Platform.runLater(() -> {
                    if (error != null) { status.setText("Supplier/product data unavailable: " + message(error)); return; }
                    @SuppressWarnings("unchecked") List<SupplierInfo> supplierRows = (List<SupplierInfo>) rows.get(0);
                    @SuppressWarnings("unchecked") List<ProductInfo> productRows = (List<ProductInfo>) rows.get(1);
                    suppliers.setItems(FXCollections.observableArrayList(supplierRows.stream().filter(SupplierInfo::active).toList()));
                    products.setItems(FXCollections.observableArrayList(productRows.stream().filter(ProductInfo::active).toList()));
                    if (!suppliers.getItems().isEmpty()) suppliers.getSelectionModel().selectFirst();
                    if (!products.getItems().isEmpty()) products.getSelectionModel().selectFirst();
                    loadQuotes();
                }));
    }

    private void loadQuotes() {
        ProductInfo product = products.getValue();
        api.supplierQuotes(product == null ? null : product.id()).whenComplete((quotes, error) -> Platform.runLater(() -> {
            if (error != null) { status.setText("Supplier quotes could not be loaded: " + message(error)); return; }
            table.getItems().setAll(quotes);
            status.setText(quotes.isEmpty() ? "No saved quotes for this selection." : quotes.size() + " saved supplier quote(s).");
        }));
    }

    private void save() {
        SupplierInfo supplier = suppliers.getValue(); ProductInfo product = products.getValue();
        if (supplier == null || product == null || quoteDate.getValue() == null
                || (validUntil.getValue() != null && validUntil.getValue().isBefore(quoteDate.getValue()))) {
            status.setText("Choose an active supplier and product, and enter valid quote dates."); return;
        }
        try {
            BigDecimal price = decimal(unitPrice.getText(), "unit price");
            BigDecimal quantity = decimal(available.getText(), "available quantity");
            int days = Integer.parseInt(leadTime.getText().trim());
            if (price.signum() < 0 || quantity.signum() < 0 || days < 1 || days > 365)
                throw new IllegalArgumentException("Enter nonnegative price/availability and a lead time from 1 to 365 days.");
            SupplierQuoteRequest request = new SupplierQuoteRequest(supplier.id(), product.id(), price, quantity,
                    days, quoteDate.getValue(), validUntil.getValue());
            status.setText("Saving supplier quote…");
            api.createSupplierQuote(request).whenComplete((saved, error) -> Platform.runLater(() -> {
                if (error != null) { status.setText("Supplier quote could not be saved: " + message(error)); return; }
                status.setText("Quote saved for " + saved.supplierName() + " · " + saved.productName() + ".");
                unitPrice.clear(); available.clear(); loadQuotes();
            }));
        } catch (NumberFormatException invalid) { status.setText("Enter valid numeric price, available quantity, and lead time values."); }
        catch (IllegalArgumentException invalid) { status.setText(invalid.getMessage()); }
    }

    private static BigDecimal decimal(String raw, String label) {
        try { return new BigDecimal(raw.trim()); }
        catch (RuntimeException invalid) { throw new NumberFormatException("Invalid " + label); }
    }

    private static void add(GridPane grid, int row, String label, javafx.scene.Node input) {
        grid.add(new Label(label), 0, row); grid.add(input, 1, row); GridPane.setHgrow(input, Priority.ALWAYS);
    }

    private static TableColumn<SupplierQuoteInfo, String> column(String title,
            java.util.function.Function<SupplierQuoteInfo, String> value) {
        TableColumn<SupplierQuoteInfo, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }

    private static String message(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        return cause.getMessage() == null ? "Check the backend connection and retry." : cause.getMessage();
    }
}
