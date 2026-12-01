package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.ApiException;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.StockAdjustmentRequest;
import com.smartstock.desktop.api.StockMovementInfo;
import com.smartstock.desktop.api.UpdateProductRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletionException;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.beans.property.ReadOnlyStringWrapper;
import java.util.concurrent.atomic.AtomicReference;

public final class ProductInventoryView extends VBox {
    private final BackendApi backendApi;
    private final TextField searchField = new TextField();
    private final Label statusMessage = new Label();
    private final TableView<ProductInfo> productTable = new TableView<>();
    private final Button detailsButton = new Button("Details & history");
    private final Button editButton = new Button("Edit");
    private final Button adjustButton = new Button("Adjust stock");
    private final Button deactivateButton = new Button("Deactivate");

    public ProductInventoryView(BackendApi backendApi) {
        this.backendApi = backendApi;
        getStyleClass().add("inventory-view");
        setSpacing(20);
        setPadding(new Insets(38, 42, 48, 42));
        setMinWidth(0);

        getChildren().addAll(createHeader(), createToolbar(), statusMessage, createTable(), createActions());
        configureTable();
        updateSelectionActions(null);
        refreshProducts("");
    }

    private VBox createHeader() {
        Label eyebrow = new Label("PRODUCT CATALOG");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("Products & inventory");
        heading.getStyleClass().add("page-heading");
        Label description = new Label("Manage product details, current stock, and adjustment history.");
        description.getStyleClass().add("page-description");
        return new VBox(8, eyebrow, heading, description);
    }

    private HBox createToolbar() {
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Search product names");
        searchField.getStyleClass().add("inventory-search");
        searchField.setOnAction(event -> refreshProducts(searchField.getText()));
        HBox.setHgrow(searchField, Priority.ALWAYS);

        Button searchButton = new Button("Search");
        searchButton.getStyleClass().add("inventory-secondary-button");
        searchButton.setOnAction(event -> refreshProducts(searchField.getText()));

        Button addButton = new Button("Add product");
        addButton.getStyleClass().add("inventory-primary-button");
        addButton.setOnAction(event -> openProductForm(null));
        toolbar.getChildren().addAll(searchField, searchButton, addButton);
        return toolbar;
    }

    private TableView<ProductInfo> createTable() {
        productTable.getStyleClass().add("product-table");
        productTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        productTable.setPlaceholder(new Label("No products have been added yet."));
        VBox.setVgrow(productTable, Priority.ALWAYS);
        return productTable;
    }

    private HBox createActions() {
        HBox actions = new HBox(9);
        actions.setAlignment(Pos.CENTER_LEFT);
        detailsButton.getStyleClass().add("inventory-secondary-button");
        editButton.getStyleClass().add("inventory-secondary-button");
        adjustButton.getStyleClass().add("inventory-secondary-button");
        deactivateButton.getStyleClass().add("inventory-danger-button");
        detailsButton.setOnAction(event -> showDetails(selectedProduct()));
        editButton.setOnAction(event -> openProductForm(selectedProduct()));
        adjustButton.setOnAction(event -> openAdjustmentForm(selectedProduct()));
        deactivateButton.setOnAction(event -> deactivateSelectedProduct(selectedProduct()));
        productTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> updateSelectionActions(selected));
        actions.getChildren().addAll(detailsButton, editButton, adjustButton, deactivateButton);
        return actions;
    }

    private void configureTable() {
        productTable.getColumns().setAll(List.of(
                column("Product", 1.6, product -> product.name()),
                column("SKU", 1.1, product -> display(product.sku())),
                column("Category", 1.0, product -> display(product.category())),
                column("Unit", 0.7, product -> product.unit()),
                column("Purchase", 0.9, product -> format(product.purchasePrice())),
                column("Selling", 0.9, product -> format(product.sellingPrice())),
                column("Current stock", 1.0, product -> format(product.currentStock()) + " " + product.unit()),
                column("Status", 0.8, product -> product.active()
                        ? (product.lowStock() ? "Low stock" : "Active")
                        : "Inactive")));
    }

    private TableColumn<ProductInfo, String> column(
            String title,
            double widthWeight,
            java.util.function.Function<ProductInfo, String> value) {
        TableColumn<ProductInfo, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(85 * widthWeight);
        return column;
    }

    private void refreshProducts(String search) {
        setStatus("Loading products...", false);
        productTable.setDisable(true);
        backendApi.listProducts(search).whenComplete((products, error) -> Platform.runLater(() -> {
            productTable.setDisable(false);
            if (error != null) {
                productTable.getItems().clear();
                productTable.setPlaceholder(new Label("Products could not be loaded."));
                setStatus(errorMessage(error), true);
                return;
            }
            productTable.getItems().setAll(products);
            productTable.setPlaceholder(new Label(search == null || search.isBlank()
                    ? "No products have been added yet."
                    : "No products match this search."));
            setStatus(products.isEmpty() ? "No products found." : products.size() + " product(s)", false);
        }));
    }

    private void openProductForm(ProductInfo product) {
        boolean creating = product == null;
        Dialog<ProductFormValues> dialog = new Dialog<>();
        dialog.setTitle(creating ? "Add product" : "Edit product");
        dialog.setHeaderText(creating
                ? "Product prices are entered by you; selling price is optional."
                : "Update product details. Stock is changed separately.");
        ButtonType saveType = new ButtonType(creating ? "Add product" : "Save changes", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        TextField name = field(product == null ? "" : product.name());
        TextField sku = field(product == null ? "" : inputText(product.sku()));
        TextField category = field(product == null ? "" : inputText(product.category()));
        TextField unit = field(product == null ? "piece" : product.unit());
        TextField purchasePrice = field(product == null ? "" : inputDecimal(product.purchasePrice()));
        TextField sellingPrice = field(product == null ? "" : inputDecimal(product.sellingPrice()));
        TextField threshold = field(product == null ? "0" : format(product.lowStockThreshold()));
        TextField openingStock = field("0");
        Label errorMessage = new Label();
        errorMessage.getStyleClass().add("inventory-form-error");

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(11);
        form.setPadding(new Insets(10, 4, 4, 4));
        addFormRow(form, 0, "Product name *", name);
        addFormRow(form, 1, "SKU / product code", sku);
        addFormRow(form, 2, "Category", category);
        addFormRow(form, 3, "Unit *", unit);
        addFormRow(form, 4, "Purchase price *", purchasePrice);
        addFormRow(form, 5, "Selling price (optional)", sellingPrice);
        addFormRow(form, 6, "Low-stock threshold *", threshold);
        if (creating) {
            addFormRow(form, 7, "Opening stock *", openingStock);
        }
        GridPane.setColumnSpan(errorMessage, 2);
        form.add(errorMessage, 0, creating ? 8 : 7);
        dialog.getDialogPane().setContent(form);

        AtomicReference<ProductFormValues> formValues = new AtomicReference<>();
        Node saveButton = dialog.getDialogPane().lookupButton(saveType);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            try {
                formValues.set(parseProductForm(
                        name, sku, category, unit, purchasePrice, sellingPrice, threshold,
                        creating ? openingStock : null));
                errorMessage.setText("");
            } catch (IllegalArgumentException exception) {
                errorMessage.setText(exception.getMessage());
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == saveType ? formValues.get() : null);

        dialog.showAndWait().ifPresent(values -> {
            if (creating) {
                CreateProductRequest request = new CreateProductRequest(
                        values.name(), values.sku(), values.category(), values.unit(),
                        values.purchasePrice(), values.sellingPrice(), values.lowStockThreshold(),
                        values.openingStock());
                backendApi.createProduct(request).whenComplete((saved, error) -> completeMutation(
                        error, "Product added."));
            } else {
                UpdateProductRequest request = new UpdateProductRequest(
                        values.name(), values.sku(), values.category(), values.unit(),
                        values.purchasePrice(), values.sellingPrice(), values.lowStockThreshold());
                backendApi.updateProduct(product.id(), request).whenComplete((saved, error) -> completeMutation(
                        error, "Product updated."));
            }
        });
    }

    private void showDetails(ProductInfo selected) {
        if (selected == null) {
            return;
        }
        setStatus("Loading product details and movement history...", false);
        backendApi.getProduct(selected.id())
                .thenCombine(backendApi.listStockMovements(selected.id()), ProductDetails::new)
                .whenComplete((details, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        setStatus(errorMessage(error), true);
                        return;
                    }
                    ProductInfo product = details.product();
                    StringBuilder text = new StringBuilder()
                            .append("Name: ").append(product.name()).append('\n')
                            .append("SKU: ").append(display(product.sku())).append('\n')
                            .append("Category: ").append(display(product.category())).append('\n')
                            .append("Unit: ").append(product.unit()).append('\n')
                            .append("Purchase price: ").append(format(product.purchasePrice())).append('\n')
                            .append("Selling price: ").append(format(product.sellingPrice())).append('\n')
                            .append("Low-stock threshold: ").append(format(product.lowStockThreshold())).append('\n')
                            .append("Current stock: ").append(format(product.currentStock()))
                            .append(' ').append(product.unit()).append("\n\n")
                            .append("Stock movement history\n");
                    if (details.movements().isEmpty()) {
                        text.append("No movements recorded.");
                    } else {
                        details.movements().forEach(movement -> text.append(movement.createdAt())
                                .append("  ").append(movement.movementType()).append("  ")
                                .append(format(movement.quantityDelta())).append(' ').append(movement.unit())
                                .append("  ").append(display(movement.reason())).append('\n'));
                    }
                    TextArea content = new TextArea(text.toString());
                    content.setEditable(false);
                    content.setWrapText(true);
                    content.setPrefRowCount(20);
                    Alert alert = new Alert(Alert.AlertType.INFORMATION);
                    alert.setTitle("Product details");
                    alert.setHeaderText(product.name());
                    alert.getDialogPane().setContent(content);
                    alert.show();
                    setStatus("Product details loaded.", false);
                }));
    }

    private void openAdjustmentForm(ProductInfo product) {
        if (product == null) {
            return;
        }
        Dialog<AdjustmentFormValues> dialog = new Dialog<>();
        dialog.setTitle("Adjust stock");
        dialog.setHeaderText("Current stock: " + format(product.currentStock()) + " " + product.unit());
        ButtonType saveType = new ButtonType("Record adjustment", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);

        TextField delta = field("");
        delta.setPromptText("Positive to add, negative to remove");
        TextField reason = field("");
        reason.setPromptText("Required; recorded in movement history");
        Label errorMessage = new Label();
        errorMessage.getStyleClass().add("inventory-form-error");

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(11);
        form.setPadding(new Insets(10, 4, 4, 4));
        addFormRow(form, 0, "Quantity change *", delta);
        addFormRow(form, 1, "Reason *", reason);
        GridPane.setColumnSpan(errorMessage, 2);
        form.add(errorMessage, 0, 2);
        dialog.getDialogPane().setContent(form);

        AtomicReference<AdjustmentFormValues> values = new AtomicReference<>();
        dialog.getDialogPane().lookupButton(saveType).addEventFilter(ActionEvent.ACTION, event -> {
            try {
                BigDecimal quantity = parseDecimal(delta.getText(), "Quantity change", true);
                if (quantity.signum() == 0) {
                    throw new IllegalArgumentException("Quantity change must not be zero.");
                }
                if (reason.getText().isBlank()) {
                    throw new IllegalArgumentException("Enter a reason for this adjustment.");
                }
                values.set(new AdjustmentFormValues(quantity, reason.getText().trim()));
                errorMessage.setText("");
            } catch (IllegalArgumentException exception) {
                errorMessage.setText(exception.getMessage());
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == saveType ? values.get() : null);
        dialog.showAndWait().ifPresent(adjustment -> backendApi.adjustStock(
                        product.id(),
                        new StockAdjustmentRequest(adjustment.quantityDelta(), adjustment.reason()))
                .whenComplete((movement, error) -> completeMutation(error, "Stock adjustment recorded.")));
    }

    private void deactivateSelectedProduct(ProductInfo product) {
        if (product == null || !product.active()) {
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Deactivate product");
        confirmation.setHeaderText("Deactivate " + product.name() + "?");
        confirmation.setContentText("This preserves its movement history and does not delete the product.");
        confirmation.showAndWait().filter(button -> button == ButtonType.OK).ifPresent(button ->
                backendApi.deactivateProduct(product.id())
                        .whenComplete((updated, error) -> completeMutation(error, "Product deactivated.")));
    }

    private ProductFormValues parseProductForm(
            TextField name,
            TextField sku,
            TextField category,
            TextField unit,
            TextField purchasePrice,
            TextField sellingPrice,
            TextField threshold,
            TextField openingStock) {
        if (name.getText().isBlank()) {
            throw new IllegalArgumentException("Enter a product name.");
        }
        if (unit.getText().isBlank()) {
            throw new IllegalArgumentException("Enter a unit (for example: piece, kg, or litre).");
        }
        BigDecimal purchase = parseDecimal(purchasePrice.getText(), "Purchase price", true);
        BigDecimal sale = parseDecimal(sellingPrice.getText(), "Selling price", false);
        BigDecimal lowStock = parseDecimal(threshold.getText(), "Low-stock threshold", true);
        BigDecimal opening = openingStock == null
                ? null
                : parseDecimal(openingStock.getText(), "Opening stock", true);
        requireNonnegative(purchase, "Purchase price");
        requireNonnegative(sale, "Selling price");
        requireNonnegative(lowStock, "Low-stock threshold");
        requireNonnegative(opening, "Opening stock");
        return new ProductFormValues(
                name.getText().trim(),
                optionalText(sku.getText()),
                optionalText(category.getText()),
                unit.getText().trim(),
                purchase,
                sale,
                lowStock,
                opening);
    }

    private BigDecimal parseDecimal(String value, String label, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) {
                throw new IllegalArgumentException("Enter a " + label.toLowerCase() + ".");
            }
            return null;
        }
        try {
            BigDecimal amount = new BigDecimal(value.trim()).stripTrailingZeros();
            if (amount.scale() > 4) {
                throw new IllegalArgumentException(label + " can have at most 4 decimal places.");
            }
            if (Math.max(0, amount.precision() - amount.scale()) > 15) {
                throw new IllegalArgumentException(label + " is too large.");
            }
            return amount;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Enter a valid " + label.toLowerCase() + ".");
        }
    }

    private void requireNonnegative(BigDecimal value, String label) {
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException(label + " cannot be negative.");
        }
    }

    private void addFormRow(GridPane form, int row, String label, Node input) {
        Label fieldLabel = new Label(label);
        fieldLabel.getStyleClass().add("inventory-form-label");
        input.getStyleClass().add("inventory-form-input");
        form.add(fieldLabel, 0, row);
        form.add(input, 1, row);
    }

    private void completeMutation(Throwable error, String successMessage) {
        Platform.runLater(() -> {
            if (error != null) {
                setStatus(errorMessage(error), true);
            } else {
                refreshProducts(searchField.getText());
                setStatus(successMessage, false);
            }
        });
    }

    private void updateSelectionActions(ProductInfo selected) {
        boolean hasSelection = selected != null;
        detailsButton.setDisable(!hasSelection);
        editButton.setDisable(!hasSelection);
        adjustButton.setDisable(!hasSelection);
        deactivateButton.setDisable(!hasSelection || !selected.active());
    }

    private ProductInfo selectedProduct() {
        return productTable.getSelectionModel().getSelectedItem();
    }

    private void setStatus(String text, boolean isError) {
        statusMessage.setText(text);
        statusMessage.getStyleClass().removeAll("inventory-status-error", "inventory-status-neutral");
        statusMessage.getStyleClass().add(isError ? "inventory-status-error" : "inventory-status-neutral");
    }

    private String errorMessage(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause instanceof ApiException
                ? cause.getMessage()
                : "The request could not be completed. Check the backend connection and try again.";
    }

    private static String optionalText(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String display(String value) {
        return value == null || value.isBlank() ? "Not set" : value;
    }

    private static String inputText(String value) {
        return value == null ? "" : value;
    }

    private static String inputDecimal(BigDecimal value) {
        return value == null ? "" : format(value);
    }

    private static String format(BigDecimal value) {
        return value == null ? "Not set" : value.stripTrailingZeros().toPlainString();
    }

    private static TextField field(String value) {
        return new TextField(value);
    }

    private record ProductFormValues(
            String name,
            String sku,
            String category,
            String unit,
            BigDecimal purchasePrice,
            BigDecimal sellingPrice,
            BigDecimal lowStockThreshold,
            BigDecimal openingStock) {
    }

    private record AdjustmentFormValues(BigDecimal quantityDelta, String reason) {
    }

    private record ProductDetails(ProductInfo product, List<StockMovementInfo> movements) {
    }
}
