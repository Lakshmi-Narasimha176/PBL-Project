package com.smartstock.desktop.purchases.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.PurchaseInfo;
import com.smartstock.desktop.api.PurchasePage;
import com.smartstock.desktop.api.PurchaseRequest;
import com.smartstock.desktop.api.PurchaseSummary;
import com.smartstock.desktop.api.ReceivePurchaseRequest;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.api.UpdatePurchasePaymentRequest;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletionException;

/**
 * Full JavaFX purchase management workspace.
 * Provides purchase history list, search/filter, creation of new purchases,
 * supplier/product selection, order and receiving workflows, partial receiving,
 * payment updates and detail view — all backed by authenticated purchase APIs.
 */
public final class PurchaseManagementView extends BorderPane {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH).withZone(ZoneId.systemDefault());
    private static final DecimalFormat MONEY_FMT =
            new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private final BackendApi backendApi;
    private final ObservableList<PurchaseSummary> purchases = FXCollections.observableArrayList();
    private final TableView<PurchaseSummary> table = new TableView<>(purchases);

    // Filter controls
    private final TextField searchField = new TextField();
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final ComboBox<String> paymentFilter = new ComboBox<>();

    // Pagination state
    private int currentPage = 0;
    private int totalPages = 0;
    private final Label pageLabel = new Label("Page 1");
    private final Button prevBtn = new Button("← Prev");
    private final Button nextBtn = new Button("Next →");

    // Status labels
    private final Label statusLabel = new Label("Loading purchases…");

    public PurchaseManagementView(BackendApi backendApi) {
        this.backendApi = java.util.Objects.requireNonNull(backendApi);
        setId("purchases-root");
        getStyleClass().add("purchase-shell");
        URL stylesheet = PurchaseManagementView.class.getResource("/com/smartstock/desktop/purchases/purchases.css");
        if (stylesheet != null) {
            getStylesheets().add(stylesheet.toExternalForm());
        }
        setTop(createTopBar());
        setCenter(createContent());
        loadPurchases();
    }

    public void refresh() {
        loadPurchases();
    }

    // ── Top bar ──────────────────────────────────────────────────────────────

    private HBox createTopBar() {
        HBox bar = new HBox(14);
        bar.getStyleClass().add("purchase-top-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(14, 24, 14, 24));

        Label title = new Label("Purchases");
        title.getStyleClass().add("purchase-section-title");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button refreshBtn = new Button("Refresh");
        refreshBtn.setId("purchase-refresh-button");
        refreshBtn.getStyleClass().add("purchase-secondary-button");
        refreshBtn.setOnAction(e -> loadPurchases());

        Button newBtn = new Button("+ New Purchase");
        newBtn.setId("purchase-new-button");
        newBtn.getStyleClass().add("purchase-primary-button");
        newBtn.setOnAction(e -> openCreateDialog());

        bar.getChildren().addAll(title, spacer, refreshBtn, newBtn);
        return bar;
    }

    // ── Main content ─────────────────────────────────────────────────────────

    private VBox createContent() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(20, 24, 24, 24));

        content.getChildren().addAll(
                createFilterBar(),
                createTableCard(),
                createPaginationBar());
        return content;
    }

    private HBox createFilterBar() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_LEFT);

        searchField.setId("purchase-search");
        searchField.setPromptText("Search supplier, invoice…");
        searchField.getStyleClass().add("purchase-search-field");
        searchField.setPrefWidth(220);
        searchField.setOnAction(e -> {
            currentPage = 0;
            loadPurchases();
        });

        statusFilter.setId("purchase-status-filter");
        statusFilter.getItems().addAll("All statuses", "DRAFT", "ORDERED", "PARTIALLY_RECEIVED",
                "RECEIVED", "CANCELLED");
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.getStyleClass().add("purchase-combo");
        statusFilter.setOnAction(e -> {
            currentPage = 0;
            loadPurchases();
        });

        paymentFilter.setId("purchase-payment-filter");
        paymentFilter.getItems().addAll("All payments", "UNPAID", "PARTIAL", "PAID");
        paymentFilter.getSelectionModel().selectFirst();
        paymentFilter.getStyleClass().add("purchase-combo");
        paymentFilter.setOnAction(e -> {
            currentPage = 0;
            loadPurchases();
        });

        Button applyBtn = new Button("Search");
        applyBtn.setId("purchase-search-button");
        applyBtn.getStyleClass().add("purchase-secondary-button");
        applyBtn.setOnAction(e -> {
            currentPage = 0;
            loadPurchases();
        });

        Button clearBtn = new Button("Clear");
        clearBtn.setId("purchase-clear-button");
        clearBtn.getStyleClass().add("purchase-ghost-button");
        clearBtn.setOnAction(e -> {
            searchField.clear();
            statusFilter.getSelectionModel().selectFirst();
            paymentFilter.getSelectionModel().selectFirst();
            currentPage = 0;
            loadPurchases();
        });

        bar.getChildren().addAll(searchField, statusFilter, paymentFilter, applyBtn, clearBtn,
                statusLabel);
        HBox.setHgrow(statusLabel, Priority.ALWAYS);
        return bar;
    }

    @SuppressWarnings("unchecked")
    private ScrollPane createTableCard() {
        table.setId("purchase-table");
        table.getStyleClass().add("purchase-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(createEmptyPlaceholder());

        TableColumn<PurchaseSummary, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().purchasedAt() != null ? DATE_FMT.format(c.getValue().purchasedAt()) : "—"));
        dateCol.setPrefWidth(100);

        TableColumn<PurchaseSummary, String> supplierCol = new TableColumn<>("Supplier");
        supplierCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().supplierName() != null ? c.getValue().supplierName() : "—"));
        supplierCol.setPrefWidth(160);

        TableColumn<PurchaseSummary, String> invoiceCol = new TableColumn<>("Invoice #");
        invoiceCol.setCellValueFactory(c -> new SimpleStringProperty(
                notBlank(c.getValue().invoiceNumber()) ? c.getValue().invoiceNumber() : "—"));
        invoiceCol.setPrefWidth(120);

        TableColumn<PurchaseSummary, String> itemsCol = new TableColumn<>("Items");
        itemsCol.setCellValueFactory(c -> new SimpleStringProperty(
                Long.toString(c.getValue().itemCount())));
        itemsCol.setPrefWidth(60);

        TableColumn<PurchaseSummary, String> amountCol = new TableColumn<>("Total (₹)");
        amountCol.setCellValueFactory(c -> new SimpleStringProperty(
                money(c.getValue().totalAmount())));
        amountCol.setPrefWidth(110);

        TableColumn<PurchaseSummary, String> statusCol = new TableColumn<>("Status");
        statusCol.setCellValueFactory(c -> new SimpleStringProperty(
                formatStatus(c.getValue().status())));
        statusCol.setPrefWidth(120);

        TableColumn<PurchaseSummary, String> paymentCol = new TableColumn<>("Payment");
        paymentCol.setCellValueFactory(c -> new SimpleStringProperty(
                formatStatus(c.getValue().paymentStatus())));
        paymentCol.setPrefWidth(100);

        TableColumn<PurchaseSummary, String> actionsCol = new TableColumn<>("Actions");
        actionsCol.setCellValueFactory(c -> new SimpleStringProperty("View"));
        actionsCol.setPrefWidth(80);
        actionsCol.setCellFactory(col -> new PurchaseActionCell(this::openDetailDialog));

        table.getColumns().addAll(
                dateCol, supplierCol, invoiceCol, itemsCol, amountCol, statusCol, paymentCol, actionsCol);

        ScrollPane scroll = new ScrollPane(table);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(true);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        return scroll;
    }

    private VBox createEmptyPlaceholder() {
        VBox box = new VBox(8);
        box.setAlignment(Pos.CENTER);
        box.setPadding(new Insets(40));
        Label title = new Label("No purchases found");
        title.getStyleClass().add("purchase-empty-title");
        Label sub = new Label("Create your first purchase order using the button above.");
        sub.getStyleClass().add("purchase-empty-sub");
        sub.setWrapText(true);
        box.getChildren().addAll(title, sub);
        return box;
    }

    private HBox createPaginationBar() {
        HBox bar = new HBox(10);
        bar.setAlignment(Pos.CENTER_RIGHT);
        bar.setPadding(new Insets(4, 0, 0, 0));

        prevBtn.setId("purchase-prev-page");
        prevBtn.getStyleClass().add("purchase-ghost-button");
        prevBtn.setDisable(true);
        prevBtn.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                loadPurchases();
            }
        });

        nextBtn.setId("purchase-next-page");
        nextBtn.getStyleClass().add("purchase-ghost-button");
        nextBtn.setDisable(true);
        nextBtn.setOnAction(e -> {
            if (currentPage < totalPages - 1) {
                currentPage++;
                loadPurchases();
            }
        });

        pageLabel.setId("purchase-page-label");
        pageLabel.getStyleClass().add("purchase-page-label");
        bar.getChildren().addAll(prevBtn, pageLabel, nextBtn);
        return bar;
    }

    // ── Data loading ──────────────────────────────────────────────────────────

    private void loadPurchases() {
        statusLabel.setText("Loading…");
        statusLabel.setStyle("");

        String search = searchField.getText() == null || searchField.getText().isBlank()
                ? null : searchField.getText().trim();
        String status = isAllFilter(statusFilter.getValue(), "All statuses") ? null : statusFilter.getValue();
        String payment = isAllFilter(paymentFilter.getValue(), "All payments") ? null : paymentFilter.getValue();

        backendApi.listPurchases(currentPage, 20, search, status, payment, null, null, "date_desc")
                .whenComplete((page, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        statusLabel.setText("Failed to load: " + apiMessage(error));
                        statusLabel.setStyle("-fx-text-fill: #a75434;");
                        purchases.clear();
                        totalPages = 0;
                        updatePaginationControls();
                        return;
                    }
                    List<PurchaseSummary> content = page == null || page.content() == null
                            ? List.of() : page.content();
                    purchases.setAll(content);
                    currentPage = page == null ? 0 : page.number();
                    totalPages = page == null ? 0 : page.totalPages();
                    long totalElements = page == null ? content.size() : page.totalElements();
                    updatePaginationControls();
                    statusLabel.setText(totalElements + " purchase" + (totalElements == 1 ? "" : "s") + " found");
                    statusLabel.setStyle("");
                }));
    }

    private void updatePaginationControls() {
        pageLabel.setText("Page " + (currentPage + 1) + " of " + Math.max(1, totalPages));
        prevBtn.setDisable(currentPage <= 0);
        nextBtn.setDisable(totalPages <= 0 || currentPage >= totalPages - 1);
    }

    // ── Create purchase dialog ─────────────────────────────────────────────────

    private void openCreateDialog() {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("New Purchase Order");
        dialog.setHeaderText("Create a new purchase order");
        dialog.getDialogPane().setPrefSize(680, 560);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.setText("Create Purchase");
        okButton.setId("purchase-create-confirm");

        VBox form = buildPurchaseForm(null, okButton, dialog);
        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("purchase-dialog-scroll");
        dialog.getDialogPane().setContent(scroll);
        dialog.showAndWait();
    }

    private VBox buildPurchaseForm(PurchaseInfo existing, Button submitButton, Dialog<?> dialog) {
        VBox form = new VBox(16);
        form.setPadding(new Insets(16));

        // Supplier selection
        ComboBox<SupplierInfo> supplierCombo = new ComboBox<>();
        supplierCombo.setId("purchase-form-supplier");
        supplierCombo.setPlaceholder(new Label("Loading suppliers…"));
        supplierCombo.getStyleClass().add("purchase-combo");
        supplierCombo.setMaxWidth(Double.MAX_VALUE);
        supplierCombo.setConverter(new javafx.util.StringConverter<>() {
            @Override
            public String toString(SupplierInfo s) {
                return s == null ? "" : s.name();
            }
            @Override
            public SupplierInfo fromString(String s) { return null; }
        });
        backendApi.listSuppliers().whenComplete((suppliers, err) -> Platform.runLater(() -> {
            if (err == null) {
                List<SupplierInfo> selectable = suppliers == null ? List.of() : suppliers.stream()
                        .filter(s -> s.active() || (existing != null && s.id().equals(existing.supplierId())))
                        .toList();
                supplierCombo.getItems().setAll(selectable);
                if (selectable.isEmpty()) {
                    supplierCombo.setPlaceholder(new Label("No active suppliers available."));
                }
                if (existing != null) {
                    selectable.stream()
                            .filter(s -> s.id().equals(existing.supplierId()))
                            .findFirst()
                            .ifPresent(supplierCombo.getSelectionModel()::select);
                }
            } else {
                supplierCombo.setPlaceholder(new Label("Could not load suppliers: " + apiMessage(err)));
            }
        }));

        // Invoice and date fields
        TextField invoiceField = new TextField(existing != null ? nvl(existing.invoiceNumber()) : "");
        invoiceField.setId("purchase-form-invoice");
        invoiceField.setPromptText("Invoice number (optional)");
        invoiceField.getStyleClass().add("purchase-field");

        DatePicker invoiceDatePicker = new DatePicker(existing != null ? existing.invoiceDate() : null);
        invoiceDatePicker.setId("purchase-form-invoice-date");
        invoiceDatePicker.setPromptText("Invoice date (optional)");
        invoiceDatePicker.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> paymentStatusCombo = new ComboBox<>();
        paymentStatusCombo.setId("purchase-form-payment-status");
        paymentStatusCombo.getItems().addAll("UNPAID", "PARTIAL", "PAID");
        paymentStatusCombo.getSelectionModel().select(
                existing != null ? existing.paymentStatus() : "UNPAID");
        paymentStatusCombo.getStyleClass().add("purchase-combo");

        TextField paymentMethodField = new TextField(existing != null ? nvl(existing.paymentMethod()) : "");
        paymentMethodField.setId("purchase-form-payment-method");
        paymentMethodField.setPromptText("Payment method (e.g. Cash, UPI)");
        paymentMethodField.getStyleClass().add("purchase-field");

        TextField notesField = new TextField(existing != null ? nvl(existing.notes()) : "");
        notesField.setId("purchase-form-notes");
        notesField.setPromptText("Notes (optional)");
        notesField.getStyleClass().add("purchase-field");

        TextField additionalChargesField = new TextField(
                existing != null ? existing.additionalCharges().toPlainString() : "0.00");
        additionalChargesField.setId("purchase-form-additional-charges");
        additionalChargesField.setPromptText("Additional charges (₹)");
        additionalChargesField.getStyleClass().add("purchase-field");

        // Line items
        Label itemsTitle = new Label("Order Items");
        itemsTitle.getStyleClass().add("purchase-form-section-title");
        VBox itemsContainer = new VBox(8);
        itemsContainer.setId("purchase-form-items");
        List<PurchaseItemRow> itemRows = new ArrayList<>();

        if (existing != null && existing.items() != null) {
            for (PurchaseInfo.Item item : existing.items()) {
                PurchaseItemRow row = new PurchaseItemRow(backendApi, item, itemsContainer, itemRows);
                itemRows.add(row);
                itemsContainer.getChildren().add(row.getNode());
            }
        } else {
            PurchaseItemRow firstRow = new PurchaseItemRow(backendApi, null, itemsContainer, itemRows);
            itemRows.add(firstRow);
            itemsContainer.getChildren().add(firstRow.getNode());
        }

        Button addItemBtn = new Button("+ Add Item");
        addItemBtn.setId("purchase-form-add-item");
        addItemBtn.getStyleClass().add("purchase-ghost-button");
        addItemBtn.setOnAction(e -> {
            PurchaseItemRow row = new PurchaseItemRow(backendApi, null, itemsContainer, itemRows);
            itemRows.add(row);
            itemsContainer.getChildren().add(row.getNode());
        });

        Label errorLabel = new Label();
        errorLabel.setId("purchase-form-error");
        errorLabel.getStyleClass().add("purchase-form-error");
        errorLabel.setWrapText(true);

        submitButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            errorLabel.setText("");
            SupplierInfo selectedSupplier = supplierCombo.getSelectionModel().getSelectedItem();
            if (selectedSupplier == null) {
                errorLabel.setText("Please select a supplier.");
                return;
            }
            List<PurchaseRequest.Item> requestItems = new ArrayList<>();
            for (PurchaseItemRow row : itemRows) {
                PurchaseRequest.Item item = row.toRequestItem();
                if (item == null) {
                    errorLabel.setText("Each item must have a product, positive quantity, nonnegative cost/discount/tax (max 4 decimals).");
                    return;
                }
                requestItems.add(item);
            }
            if (requestItems.isEmpty()) {
                errorLabel.setText("Add at least one line item.");
                return;
            }
            BigDecimal charges;
            try {
                String chargesText = additionalChargesField.getText() == null
                        ? "" : additionalChargesField.getText().trim();
                charges = chargesText.isEmpty() ? BigDecimal.ZERO : new BigDecimal(chargesText);
                if (charges.compareTo(BigDecimal.ZERO) < 0 || charges.stripTrailingZeros().scale() > 4) {
                    errorLabel.setText("Additional charges must be nonnegative with at most 4 decimals.");
                    return;
                }
            } catch (NumberFormatException ex) {
                errorLabel.setText("Additional charges must be a valid number.");
                return;
            }
            submitButton.setDisable(true);
            errorLabel.setText("Saving…");

            PurchaseRequest request = new PurchaseRequest(
                    selectedSupplier.id(),
                    existing != null && existing.purchasedAt() != null ? existing.purchasedAt() : Instant.now(),
                    invoiceField.getText().isBlank() ? null : invoiceField.getText().trim(),
                    invoiceDatePicker.getValue(),
                    paymentStatusCombo.getValue(),
                    paymentMethodField.getText().isBlank() ? null : paymentMethodField.getText().trim(),
                    notesField.getText().isBlank() ? null : notesField.getText().trim(),
                    charges,
                    requestItems);

            if (existing == null) {
                backendApi.createPurchase(request)
                        .whenComplete((created, err) -> Platform.runLater(() -> {
                            submitButton.setDisable(false);
                            if (err != null) {
                                errorLabel.setText("Failed to create: " + apiMessage(err));
                            } else {
                                dialog.close();
                                loadPurchases();
                            }
                        }));
            } else {
                backendApi.updatePurchaseDraft(existing.id(), request)
                        .whenComplete((updated, err) -> Platform.runLater(() -> {
                            submitButton.setDisable(false);
                            if (err != null) {
                                errorLabel.setText("Failed to update: " + apiMessage(err));
                            } else {
                                dialog.close();
                                loadPurchases();
                            }
                        }));
            }
        });

        form.getChildren().addAll(
                formRow("Supplier *", supplierCombo),
                formRow("Invoice Number", invoiceField),
                formRow("Invoice Date", invoiceDatePicker),
                formRow("Payment Status *", paymentStatusCombo),
                formRow("Payment Method", paymentMethodField),
                formRow("Additional Charges (₹)", additionalChargesField),
                formRow("Notes", notesField),
                itemsTitle,
                itemsContainer,
                addItemBtn,
                errorLabel);
        return form;
    }

    // ── Detail dialog ──────────────────────────────────────────────────────────

    private void openDetailDialog(PurchaseSummary summary) {
        backendApi.getPurchase(summary.id())
                .whenComplete((purchase, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        showError("Could not load purchase details: " + apiMessage(error));
                        return;
                    }
                    showPurchaseDetail(purchase);
                }));
    }

    private void showPurchaseDetail(PurchaseInfo purchase) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Purchase Order #" + purchase.id());
        dialog.getDialogPane().setPrefSize(780, 620);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox content = new VBox(16);
        content.setPadding(new Insets(16));

        // Header info
        HBox header = new HBox(20);
        header.getChildren().addAll(
                infoBlock("Supplier", nvlOrDash(purchase.supplierName())),
                infoBlock("Invoice #", nvlOrDash(purchase.invoiceNumber())),
                infoBlock("Purchase Date", purchase.purchasedAt() != null ? DATE_FMT.format(purchase.purchasedAt()) : "—"),
                infoBlock("Invoice Date", purchase.invoiceDate() != null ? purchase.invoiceDate().toString() : "—"),
                infoBlock("Status", formatStatus(purchase.status())),
                infoBlock("Payment", formatStatus(purchase.paymentStatus())
                        + (notBlank(purchase.paymentMethod()) ? " (" + purchase.paymentMethod() + ")" : "")));

        HBox totalsRow = new HBox(20);
        totalsRow.getChildren().addAll(
                infoBlock("Subtotal", "₹" + money(purchase.subtotal())),
                infoBlock("Discount", "₹" + money(purchase.discountAmount())),
                infoBlock("Tax", "₹" + money(purchase.taxAmount())),
                infoBlock("Additional Charges", "₹" + money(purchase.additionalCharges())),
                infoBlock("Total", "₹" + money(purchase.totalAmount())));

        // Status actions
        HBox actions = buildActionButtons(purchase, dialog);

        // Items table
        Label itemsTitle = new Label("Line Items");
        itemsTitle.getStyleClass().add("purchase-form-section-title");
        TableView<PurchaseInfo.Item> itemsTable = buildItemsTable(purchase.items());

        content.getChildren().addAll(header, totalsRow, actions);
        if (notBlank(purchase.notes())) {
            content.getChildren().add(infoBlock("Notes", purchase.notes()));
        }
        content.getChildren().addAll(itemsTitle, itemsTable);
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        dialog.getDialogPane().setContent(scroll);
        dialog.showAndWait();
    }

    private HBox buildActionButtons(PurchaseInfo purchase, Dialog<?> parent) {
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        String status = purchase.status();

        if ("DRAFT".equals(status)) {
            Button editBtn = new Button("Edit Draft");
            editBtn.setId("purchase-action-edit");
            editBtn.getStyleClass().add("purchase-secondary-button");
            editBtn.setOnAction(e -> {
                parent.close();
                openEditDialog(purchase);
            });
            Button orderBtn = new Button("Mark Ordered");
            orderBtn.setId("purchase-action-order");
            orderBtn.getStyleClass().add("purchase-primary-button");
            orderBtn.setOnAction(e -> {
                orderBtn.setDisable(true);
                backendApi.orderPurchase(purchase.id())
                        .whenComplete((updated, err) -> Platform.runLater(() -> {
                            parent.close();
                            if (err != null) showError("Could not order: " + apiMessage(err));
                            else loadPurchases();
                        }));
            });
            Button cancelBtn = new Button("Cancel");
            cancelBtn.setId("purchase-action-cancel");
            cancelBtn.getStyleClass().add("purchase-danger-button");
            cancelBtn.setOnAction(e -> confirmAndCancel(cancelBtn, purchase, parent));
            row.getChildren().addAll(editBtn, orderBtn, cancelBtn);
        } else if ("ORDERED".equals(status) || "PARTIALLY_RECEIVED".equals(status)) {
            Button receiveBtn = new Button("Receive Stock");
            receiveBtn.setId("purchase-action-receive");
            receiveBtn.getStyleClass().add("purchase-primary-button");
            receiveBtn.setOnAction(e -> {
                parent.close();
                openReceiveDialog(purchase);
            });
            Button cancelBtn = new Button("Cancel");
            cancelBtn.setId("purchase-action-cancel");
            cancelBtn.getStyleClass().add("purchase-danger-button");
            cancelBtn.setOnAction(e -> confirmAndCancel(cancelBtn, purchase, parent));
            row.getChildren().addAll(receiveBtn, cancelBtn);
        }

        // Payment update available for non-cancelled orders
        if (!"CANCELLED".equals(status)) {
            Button payBtn = new Button("Update Payment");
            payBtn.setId("purchase-action-payment");
            payBtn.getStyleClass().add("purchase-secondary-button");
            payBtn.setOnAction(e -> {
                parent.close();
                openPaymentDialog(purchase);
            });
            row.getChildren().add(payBtn);
        }

        return row;
    }

    private void confirmAndCancel(Button cancelBtn, PurchaseInfo purchase, Dialog<?> parent) {
        cancelBtn.setDisable(true);
        backendApi.cancelPurchase(purchase.id())
                .whenComplete((updated, err) -> Platform.runLater(() -> {
                    parent.close();
                    if (err != null) showError("Could not cancel: " + apiMessage(err));
                    else loadPurchases();
                }));
    }

    private void openEditDialog(PurchaseInfo purchase) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Edit Draft Purchase #" + purchase.id());
        dialog.getDialogPane().setPrefSize(680, 560);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.setText("Save Changes");
        VBox form = buildPurchaseForm(purchase, okButton, dialog);
        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        dialog.getDialogPane().setContent(scroll);
        dialog.showAndWait();
    }

    private void openReceiveDialog(PurchaseInfo purchase) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Receive Stock — Purchase #" + purchase.id());
        dialog.getDialogPane().setPrefSize(640, 480);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.setText("Confirm Receipt");
        okButton.setId("purchase-receive-confirm");

        VBox form = new VBox(14);
        form.setPadding(new Insets(16));
        Label intro = new Label("Enter quantities received in this delivery (added to previously received units):");
        intro.getStyleClass().add("purchase-form-hint");
        form.getChildren().add(intro);

        List<ReceiveItemRow> receiveRows = new ArrayList<>();
        if (purchase.items() != null) {
            for (PurchaseInfo.Item item : purchase.items()) {
                if (item.remainingQuantity().compareTo(BigDecimal.ZERO) > 0) {
                    ReceiveItemRow row = new ReceiveItemRow(item);
                    receiveRows.add(row);
                    form.getChildren().add(row.getNode());
                }
            }
        }

        if (receiveRows.isEmpty()) {
            form.getChildren().add(new Label("All items have been fully received."));
            okButton.setDisable(true);
        }

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("purchase-form-error");
        errorLabel.setWrapText(true);
        form.getChildren().add(errorLabel);

        okButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            List<ReceivePurchaseRequest.Item> items;
            try {
                items = buildReceiveRequestItems(receiveRows);
            } catch (IllegalArgumentException validationError) {
                errorLabel.setText(validationError.getMessage());
                return;
            }
            okButton.setDisable(true);
            errorLabel.setText("Recording receipt…");
            backendApi.receivePurchase(purchase.id(), new ReceivePurchaseRequest(items))
                    .whenComplete((updated, err) -> Platform.runLater(() -> {
                        okButton.setDisable(false);
                        if (err != null) {
                            errorLabel.setText("Failed: " + apiMessage(err));
                        } else {
                            dialog.close();
                            loadPurchases();
                        }
                    }));
        });

        ScrollPane scroll = new ScrollPane(form);
        scroll.setFitToWidth(true);
        dialog.getDialogPane().setContent(scroll);
        dialog.showAndWait();
    }

    private void openPaymentDialog(PurchaseInfo purchase) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Update Payment — Purchase #" + purchase.id());
        dialog.getDialogPane().setPrefSize(400, 260);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        Button okButton = (Button) dialog.getDialogPane().lookupButton(ButtonType.OK);
        okButton.setText("Update Payment");
        okButton.setId("purchase-payment-confirm");

        VBox form = new VBox(14);
        form.setPadding(new Insets(16));

        ComboBox<String> statusCombo = new ComboBox<>();
        statusCombo.setId("purchase-payment-status-combo");
        statusCombo.getItems().addAll("UNPAID", "PARTIAL", "PAID");
        statusCombo.getSelectionModel().select(purchase.paymentStatus());
        statusCombo.getStyleClass().add("purchase-combo");
        statusCombo.setMaxWidth(Double.MAX_VALUE);

        TextField methodField = new TextField(nvl(purchase.paymentMethod()));
        methodField.setId("purchase-payment-method-field");
        methodField.setPromptText("Payment method (e.g. Cash, UPI, Bank Transfer)");
        methodField.getStyleClass().add("purchase-field");

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("purchase-form-error");

        form.getChildren().addAll(
                formRow("Payment Status *", statusCombo),
                formRow("Payment Method", methodField),
                errorLabel);

        okButton.addEventFilter(ActionEvent.ACTION, e -> {
            e.consume();
            if (statusCombo.getValue() == null) {
                errorLabel.setText("Select a payment status.");
                return;
            }
            okButton.setDisable(true);
            errorLabel.setText("Saving…");
            backendApi.updatePurchasePayment(purchase.id(),
                    new UpdatePurchasePaymentRequest(statusCombo.getValue(),
                            methodField.getText().isBlank() ? null : methodField.getText().trim()))
                    .whenComplete((updated, err) -> Platform.runLater(() -> {
                        okButton.setDisable(false);
                        if (err != null) {
                            errorLabel.setText("Failed: " + apiMessage(err));
                        } else {
                            dialog.close();
                            loadPurchases();
                        }
                    }));
        });

        dialog.getDialogPane().setContent(form);
        dialog.showAndWait();
    }

    // ── Items table ────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private TableView<PurchaseInfo.Item> buildItemsTable(List<PurchaseInfo.Item> items) {
        TableView<PurchaseInfo.Item> table = new TableView<>();
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPrefHeight(220);

        TableColumn<PurchaseInfo.Item, String> productCol = new TableColumn<>("Product");
        productCol.setCellValueFactory(c -> new SimpleStringProperty(nvl(c.getValue().productName())));
        TableColumn<PurchaseInfo.Item, String> qtyCol = new TableColumn<>("Qty");
        qtyCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().quantity().toPlainString()));
        TableColumn<PurchaseInfo.Item, String> rcvdCol = new TableColumn<>("Received");
        rcvdCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().receivedQuantity().toPlainString()));
        TableColumn<PurchaseInfo.Item, String> remCol = new TableColumn<>("Remaining");
        remCol.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().remainingQuantity().toPlainString()));
        TableColumn<PurchaseInfo.Item, String> costCol = new TableColumn<>("Unit Cost");
        costCol.setCellValueFactory(c -> new SimpleStringProperty("₹" + money(c.getValue().unitCost())));
        TableColumn<PurchaseInfo.Item, String> discCol = new TableColumn<>("Discount");
        discCol.setCellValueFactory(c -> new SimpleStringProperty("₹" + money(c.getValue().discountAmount())));
        TableColumn<PurchaseInfo.Item, String> taxCol = new TableColumn<>("Tax %");
        taxCol.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().taxRate() == null ? "0%" : c.getValue().taxRate().stripTrailingZeros().toPlainString() + "%"));
        TableColumn<PurchaseInfo.Item, String> totalCol = new TableColumn<>("Line Total");
        totalCol.setCellValueFactory(c -> new SimpleStringProperty("₹" + money(c.getValue().lineTotal())));

        table.getColumns().addAll(productCol, qtyCol, rcvdCol, remCol, costCol, discCol, taxCol, totalCol);
        if (items != null) {
            table.getItems().addAll(items);
        }
        return table;
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private static HBox formRow(String label, javafx.scene.Node control) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Label lbl = new Label(label);
        lbl.getStyleClass().add("purchase-form-label");
        lbl.setMinWidth(180);
        HBox.setHgrow(control, Priority.ALWAYS);
        ((Region) control).setMaxWidth(Double.MAX_VALUE);
        row.getChildren().addAll(lbl, control);
        return row;
    }

    private static VBox infoBlock(String label, String value) {
        VBox block = new VBox(2);
        Label lbl = new Label(label);
        lbl.getStyleClass().add("purchase-detail-label");
        Label val = new Label(value);
        val.getStyleClass().add("purchase-detail-value");
        val.setWrapText(true);
        block.getChildren().addAll(lbl, val);
        return block;
    }

    private static String formatStatus(String status) {
        if (status == null) return "—";
        return switch (status) {
            case "DRAFT" -> "Draft";
            case "ORDERED" -> "Ordered";
            case "PARTIALLY_RECEIVED" -> "Part. Received";
            case "RECEIVED" -> "Received";
            case "CANCELLED" -> "Cancelled";
            case "UNPAID" -> "Unpaid";
            case "PARTIAL" -> "Partial";
            case "PAID" -> "Paid";
            default -> status;
        };
    }

    private static String money(BigDecimal amount) {
        return amount == null ? "0.00" : MONEY_FMT.format(amount);
    }

    private static String nvlOrDash(String s) {
        return (s == null || s.isBlank()) ? "—" : s;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static boolean isAllFilter(String value, String allLabel) {
        return value == null || value.equals(allLabel);
    }

    private static String apiMessage(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String msg = cause.getMessage();
        return (msg == null || msg.isBlank()) ? "Unknown error." : msg;
    }

    private void showError(String message) {
        statusLabel.setText(message);
        statusLabel.setStyle("-fx-text-fill: #a75434;");
    }

    // ── Inner cell factory ────────────────────────────────────────────────────

    private static class PurchaseActionCell
            extends javafx.scene.control.TableCell<PurchaseSummary, String> {
        private final java.util.function.Consumer<PurchaseSummary> handler;
        private final Button button = new Button("View");

        PurchaseActionCell(java.util.function.Consumer<PurchaseSummary> handler) {
            this.handler = handler;
            button.getStyleClass().add("purchase-row-action");
            button.setOnAction(e -> {
                int index = getIndex();
                if (index >= 0 && index < getTableView().getItems().size()) {
                    handler.accept(getTableView().getItems().get(index));
                }
            });
        }

        @Override
        protected void updateItem(String item, boolean empty) {
            super.updateItem(item, empty);
            setGraphic(empty ? null : button);
        }
    }

    // ── Inner row classes ─────────────────────────────────────────────────────

    private static final class PurchaseItemRow {
        private final ComboBox<ProductInfo> productCombo = new ComboBox<>();
        private final TextField quantityField = new TextField("1");
        private final TextField unitCostField = new TextField("0.00");
        private final TextField discountField = new TextField("0.00");
        private final TextField taxRateField = new TextField("0.00");
        private final HBox node;

        PurchaseItemRow(BackendApi backendApi, PurchaseInfo.Item existing,
                VBox container, List<PurchaseItemRow> rows) {
            productCombo.setMaxWidth(220);
            productCombo.getStyleClass().add("purchase-combo");
            productCombo.setConverter(new javafx.util.StringConverter<>() {
                @Override
                public String toString(ProductInfo p) { return p == null ? "" : p.name(); }
                @Override
                public ProductInfo fromString(String s) { return null; }
            });
            backendApi.listProducts(null).whenComplete((products, err) ->
                    Platform.runLater(() -> {
                        if (err == null && products != null) {
                            List<ProductInfo> selectable = products.stream()
                                    .filter(p -> p.active() || (existing != null && p.id().equals(existing.productId())))
                                    .toList();
                            productCombo.getItems().setAll(selectable);
                            if (existing != null) {
                                selectable.stream()
                                        .filter(p -> p.id().equals(existing.productId()))
                                        .findFirst()
                                        .ifPresent(productCombo.getSelectionModel()::select);
                            }
                        }
                    }));

            if (existing != null) {
                quantityField.setText(existing.quantity().toPlainString());
                unitCostField.setText(existing.unitCost().toPlainString());
                discountField.setText(existing.discountAmount().toPlainString());
                taxRateField.setText(existing.taxRate().toPlainString());
            }

            for (TextField f : new TextField[]{quantityField, unitCostField, discountField, taxRateField}) {
                f.setPrefWidth(72);
                f.getStyleClass().add("purchase-field");
            }

            Button removeBtn = new Button("✕");
            removeBtn.getStyleClass().add("purchase-remove-button");

            node = new HBox(8, productCombo,
                    labeled("Qty", quantityField),
                    labeled("Cost", unitCostField),
                    labeled("Disc", discountField),
                    labeled("Tax%", taxRateField),
                    removeBtn);
            removeBtn.setOnAction(e -> {
                rows.remove(this);
                container.getChildren().remove(node);
            });
            node.setAlignment(Pos.CENTER_LEFT);
        }

        HBox getNode() { return node; }

        PurchaseRequest.Item toRequestItem() {
            if (productCombo.getValue() == null) return null;
            try {
                BigDecimal qty = new BigDecimal(quantityField.getText().trim());
                BigDecimal cost = new BigDecimal(unitCostField.getText().trim());
                BigDecimal disc = new BigDecimal(discountField.getText().trim());
                BigDecimal tax = new BigDecimal(taxRateField.getText().trim());
                if (qty.compareTo(BigDecimal.ZERO) <= 0 || cost.compareTo(BigDecimal.ZERO) < 0
                        || disc.compareTo(BigDecimal.ZERO) < 0 || tax.compareTo(BigDecimal.ZERO) < 0) {
                    return null;
                }
                if (qty.stripTrailingZeros().scale() > 4 || cost.stripTrailingZeros().scale() > 4
                        || disc.stripTrailingZeros().scale() > 4 || tax.stripTrailingZeros().scale() > 4) {
                    return null;
                }
                return new PurchaseRequest.Item(productCombo.getValue().id(), qty, cost, disc, tax);
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private static VBox labeled(String label, TextField field) {
            VBox box = new VBox(2, new Label(label), field);
            box.setAlignment(Pos.CENTER_LEFT);
            return box;
        }
    }

    static List<ReceivePurchaseRequest.Item> buildReceiveRequestItems(List<ReceiveItemRow> rows) {
        List<ReceivePurchaseRequest.Item> result = new ArrayList<>();
        for (ReceiveItemRow row : rows) {
            BigDecimal qtyNow = row.getQuantity();
            if (qtyNow == null || qtyNow.compareTo(BigDecimal.ZERO) < 0
                    || qtyNow.stripTrailingZeros().scale() > 4) {
                throw new IllegalArgumentException("Enter valid nonnegative quantities (max 4 decimals).");
            }
            if (qtyNow.compareTo(row.remainingQuantity()) > 0) {
                throw new IllegalArgumentException(
                        "Quantity for " + nvl(row.productName()) + " exceeds remaining ("
                                + row.remainingQuantity().toPlainString() + ").");
            }
            if (qtyNow.compareTo(BigDecimal.ZERO) > 0) {
                BigDecimal cumulative = row.alreadyReceivedQuantity().add(qtyNow);
                result.add(new ReceivePurchaseRequest.Item(
                        row.purchaseItemId(), cumulative, row.batchNumber(), row.expiryDate()));
            }
        }
        if (result.isEmpty()) {
            throw new IllegalArgumentException("Enter a positive quantity for at least one item.");
        }
        return result;
    }

    static ReceivePurchaseRequest.Item buildCumulativeReceiveItem(
            PurchaseInfo.Item item, BigDecimal receivedNow, String batchNumber, LocalDate expiryDate) {
        ReceiveItemRow row = new ReceiveItemRow(item);
        if (receivedNow == null || receivedNow.compareTo(BigDecimal.ZERO) <= 0
                || receivedNow.compareTo(item.remainingQuantity()) > 0
                || receivedNow.stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Invalid received quantity.");
        }
        String normalizedBatch = (batchNumber == null || batchNumber.isBlank()) ? null : batchNumber.trim();
        return new ReceivePurchaseRequest.Item(
                row.purchaseItemId(), item.receivedQuantity().add(receivedNow), normalizedBatch, expiryDate);
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static final class ReceiveItemRow {
        private final PurchaseInfo.Item item;
        private final Spinner<Double> spinner;
        private final TextField batchField;
        private final DatePicker expiryPicker;
        private final HBox node;

        ReceiveItemRow(PurchaseInfo.Item item) {
            this.item = item;
            batchField = new TextField(nvl(item.suggestedBatchNumber()));
            expiryPicker = new DatePicker(item.suggestedExpiryDate());
            double remaining = item.remainingQuantity().doubleValue();
            spinner = new Spinner<>(new SpinnerValueFactory.DoubleSpinnerValueFactory(0.0, remaining, remaining, 0.1));
            spinner.setEditable(true);
            spinner.setPrefWidth(100);

            Label productLabel = new Label(nvl(item.productName()));
            productLabel.getStyleClass().add("purchase-form-label");
            productLabel.setMinWidth(150);

            Label remainingLabel = new Label("(rcvd: " + item.receivedQuantity().toPlainString()
                    + ", rem: " + item.remainingQuantity().toPlainString() + ")");
            remainingLabel.getStyleClass().add("purchase-form-hint");

            batchField.setPromptText("Batch #");
            batchField.setPrefWidth(95);
            batchField.getStyleClass().add("purchase-field");

            expiryPicker.setPromptText("Expiry date");
            expiryPicker.setPrefWidth(130);

            node = new HBox(8, productLabel, spinner, remainingLabel, batchField, expiryPicker);
            node.setAlignment(Pos.CENTER_LEFT);
        }

        HBox getNode() { return node; }
        Long purchaseItemId() { return item.id(); }
        String productName() { return item.productName(); }
        BigDecimal alreadyReceivedQuantity() { return item.receivedQuantity(); }
        BigDecimal remainingQuantity() { return item.remainingQuantity(); }
        String batchNumber() {
            return batchField.getText() == null || batchField.getText().isBlank()
                    ? null : batchField.getText().trim();
        }
        LocalDate expiryDate() { return expiryPicker.getValue(); }
        BigDecimal getQuantity() {
            try {
                String text = spinner.getEditor().getText();
                return text == null || text.isBlank() ? BigDecimal.ZERO : new BigDecimal(text.trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private static String nvl(String s) { return s == null ? "" : s; }
    }
}
