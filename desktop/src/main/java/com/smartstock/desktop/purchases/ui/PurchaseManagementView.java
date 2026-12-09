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
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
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
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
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

    // Status labels
    private final Label statusLabel = new Label("Loading purchases…");

    public PurchaseManagementView(BackendApi backendApi) {
        this.backendApi = backendApi;
        getStyleClass().add("purchase-shell");
        setTop(createTopBar());
        setCenter(createContent());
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

        Button newBtn = new Button("+ New Purchase");
        newBtn.setId("purchase-new-button");
        newBtn.getStyleClass().add("purchase-primary-button");
        newBtn.setOnAction(e -> openCreateDialog());

        bar.getChildren().addAll(title, spacer, newBtn);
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

        statusFilter.setId("purchase-status-filter");
        statusFilter.getItems().addAll("All statuses", "DRAFT", "ORDERED", "PARTIALLY_RECEIVED",
                "RECEIVED", "CANCELLED");
        statusFilter.getSelectionModel().selectFirst();
        statusFilter.getStyleClass().add("purchase-combo");

        paymentFilter.setId("purchase-payment-filter");
        paymentFilter.getItems().addAll("All payments", "UNPAID", "PARTIAL", "PAID");
        paymentFilter.getSelectionModel().selectFirst();
        paymentFilter.getStyleClass().add("purchase-combo");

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

        Button prevBtn = new Button("← Prev");
        prevBtn.setId("purchase-prev-page");
        prevBtn.getStyleClass().add("purchase-ghost-button");
        prevBtn.setOnAction(e -> {
            if (currentPage > 0) {
                currentPage--;
                loadPurchases();
            }
        });

        Button nextBtn = new Button("Next →");
        nextBtn.setId("purchase-next-page");
        nextBtn.getStyleClass().add("purchase-ghost-button");
        nextBtn.setOnAction(e -> {
            if (currentPage < totalPages - 1) {
                currentPage++;
                loadPurchases();
            }
        });

        pageLabel.getStyleClass().add("purchase-page-label");
        bar.getChildren().addAll(prevBtn, pageLabel, nextBtn);
        return bar;
    }

    // ── Data loading ──────────────────────────────────────────────────────────

    private void loadPurchases() {
        statusLabel.setText("Loading…");
        statusLabel.setStyle("");

        String search = searchField.getText().isBlank() ? null : searchField.getText().trim();
        String status = isAllFilter(statusFilter.getValue(), "All statuses") ? null : statusFilter.getValue();
        String payment = isAllFilter(paymentFilter.getValue(), "All payments") ? null : paymentFilter.getValue();

        backendApi.listPurchases(currentPage, 20, search, status, payment, null, null, "date_desc")
                .whenComplete((page, error) -> Platform.runLater(() -> {
                    if (error != null) {
                        statusLabel.setText("Failed to load: " + apiMessage(error));
                        statusLabel.setStyle("-fx-text-fill: #a75434;");
                        purchases.clear();
                        return;
                    }
                    purchases.setAll(page.content());
                    totalPages = page.totalPages();
                    pageLabel.setText("Page " + (page.number() + 1) + " of " + Math.max(1, page.totalPages()));
                    statusLabel.setText(page.totalElements() + " purchase" + (page.totalElements() == 1 ? "" : "s") + " found");
                    statusLabel.setStyle("");
                }));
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
                supplierCombo.getItems().setAll(suppliers);
                if (existing != null) {
                    suppliers.stream()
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

        submitButton.setOnAction(e -> {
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
                    errorLabel.setText("Each item must have a product, positive quantity and unit cost.");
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
                charges = new BigDecimal(additionalChargesField.getText().trim());
            } catch (NumberFormatException ex) {
                errorLabel.setText("Additional charges must be a valid number.");
                return;
            }
            submitButton.setDisable(true);
            errorLabel.setText("Saving…");

            PurchaseRequest request = new PurchaseRequest(
                    selectedSupplier.id(),
                    Instant.now(),
                    invoiceField.getText().isBlank() ? null : invoiceField.getText().trim(),
                    null,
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
        dialog.getDialogPane().setPrefSize(720, 580);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox content = new VBox(16);
        content.setPadding(new Insets(16));

        // Header info
        HBox header = new HBox(20);
        header.getChildren().addAll(
                infoBlock("Supplier", nvl(purchase.supplierName())),
                infoBlock("Invoice #", nvl(purchase.invoiceNumber())),
                infoBlock("Status", formatStatus(purchase.status())),
                infoBlock("Payment", formatStatus(purchase.paymentStatus())),
                infoBlock("Total", "₹" + money(purchase.totalAmount())));

        // Status actions
        HBox actions = buildActionButtons(purchase, dialog);

        // Items table
        Label itemsTitle = new Label("Line Items");
        itemsTitle.getStyleClass().add("purchase-form-section-title");
        TableView<PurchaseInfo.Item> itemsTable = buildItemsTable(purchase.items());

        content.getChildren().addAll(header, actions, itemsTitle, itemsTable);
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
            cancelBtn.setOnAction(e -> confirmAndCancel(purchase, parent));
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
            cancelBtn.setOnAction(e -> confirmAndCancel(purchase, parent));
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

    private void confirmAndCancel(PurchaseInfo purchase, Dialog<?> parent) {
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
        Label intro = new Label("Enter the quantities received for each line item:");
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
        form.getChildren().add(errorLabel);

        okButton.setOnAction(e -> {
            List<ReceivePurchaseRequest.Item> items = new ArrayList<>();
            for (ReceiveItemRow row : receiveRows) {
                BigDecimal qty = row.getQuantity();
                if (qty == null || qty.compareTo(BigDecimal.ZERO) <= 0) {
                    errorLabel.setText("Enter a valid received quantity for each item.");
                    return;
                }
                items.add(new ReceivePurchaseRequest.Item(row.purchaseItemId(), qty));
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

        okButton.setOnAction(e -> {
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
        TableColumn<PurchaseInfo.Item, String> totalCol = new TableColumn<>("Line Total");
        totalCol.setCellValueFactory(c -> new SimpleStringProperty("₹" + money(c.getValue().lineTotal())));

        table.getColumns().addAll(productCol, qtyCol, rcvdCol, remCol, costCol, totalCol);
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

    private static String nvl(String s) {
        return s == null ? "" : s;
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
                PurchaseSummary summary = getTableView().getItems().get(getIndex());
                handler.accept(summary);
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
                        if (err == null) {
                            productCombo.getItems().setAll(products);
                            if (existing != null) {
                                products.stream()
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
                if (qty.compareTo(BigDecimal.ZERO) <= 0 || cost.compareTo(BigDecimal.ZERO) < 0) return null;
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

    private static final class ReceiveItemRow {
        private final PurchaseInfo.Item item;
        private final Spinner<Double> spinner;
        private final HBox node;

        ReceiveItemRow(PurchaseInfo.Item item) {
            this.item = item;
            double remaining = item.remainingQuantity().doubleValue();
            spinner = new Spinner<>(new SpinnerValueFactory.DoubleSpinnerValueFactory(0.0, remaining, remaining, 0.1));
            spinner.setEditable(true);
            spinner.setPrefWidth(100);

            Label productLabel = new Label(nvl(item.productName()));
            productLabel.getStyleClass().add("purchase-form-label");
            productLabel.setMinWidth(200);

            Label remainingLabel = new Label("(remaining: " + item.remainingQuantity().toPlainString() + ")");
            remainingLabel.getStyleClass().add("purchase-form-hint");

            node = new HBox(12, productLabel, spinner, remainingLabel);
            node.setAlignment(Pos.CENTER_LEFT);
        }

        HBox getNode() { return node; }
        Long purchaseItemId() { return item.id(); }
        BigDecimal getQuantity() {
            try {
                return new BigDecimal(spinner.getEditor().getText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }

        private static String nvl(String s) { return s == null ? "" : s; }
    }
}
