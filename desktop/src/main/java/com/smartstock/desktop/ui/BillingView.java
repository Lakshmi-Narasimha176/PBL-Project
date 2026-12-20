package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.ApiException;
import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleInfo;
import com.smartstock.desktop.api.SaleRequest;
import com.smartstock.desktop.api.SalesPage;
import com.smartstock.desktop.api.SaleReturnInfo;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import com.smartstock.desktop.billing.model.SaleAmounts;
import com.smartstock.desktop.billing.service.BillingService;
import com.smartstock.desktop.billing.service.SaleResponseValidator;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.application.Platform;
import javafx.print.Paper;
import javafx.print.PageOrientation;
import javafx.print.PrinterJob;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.stage.Stage;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletionException;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

public final class BillingView extends VBox {
    static final double INVOICE_PREVIEW_WIDTH = 850;
    static final double INVOICE_PREVIEW_HEIGHT = 700;
    private static final int PRINT_LINES_PER_PAGE = 9;
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final DateTimeFormatter INVOICE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);
    private static final NumberFormat CURRENCY = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

    private final BackendApi backendApi;
    private final BillingService billingService = new BillingService();
    private List<Product> products = List.of();
    private final ObservableList<CartItem> cartItems = FXCollections.observableArrayList();
    private final TextField searchField = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final TilePane productGrid = new TilePane();
    private final Label catalogCountLabel = new Label();
    private final TableView<CartItem> cartTable = new TableView<>(cartItems);
    private final Label invoiceNumberLabel = new Label();
    private final Label invoiceDateLabel = new Label();
    private final Label cartCountLabel = new Label();
    private final Label subtotalValue = new Label(formatCurrency(ZERO));
    private final Label discountValue = new Label(formatCurrency(ZERO));
    private final Label taxableValue = new Label(formatCurrency(ZERO));
    private final Label taxValue = new Label(formatCurrency(ZERO));
    private final Label totalValue = new Label(formatCurrency(ZERO));
    private final Label changeValue = new Label("—");
    private final Label statusMessage = new Label();
    private final VBox taxBreakdown = new VBox(5);
    private final TextField billDiscountField = new TextField("0");
    private final TextField taxRateField = new TextField();
    private final ComboBox<PaymentMethod> paymentMethod =
            new ComboBox<>(FXCollections.observableArrayList(PaymentMethod.values()));
    private final TextField amountReceivedField = new TextField("0.00");
    private final Button completeSaleButton = new Button("Complete sale");
    private final Button previewButton = new Button("Print preview");
    private final Button printButton = new Button("Print invoice");
    private final Button clearCartButton = new Button("Clear cart");
    private final Button newBillButton = new Button("New bill");
    private final VBox recoveryPanel = new VBox(8);
    private final Button checkHistoryButton = new Button("Check Sales History");
    private final Button acknowledgeHistoryButton = new Button("I checked Sales History — Start a fresh bill");
    private final ListView<SaleInfo> salesHistoryList = new ListView<>();
    private final VBox selectedSaleDetails = new VBox(4);
    private final Label historyStatusLabel = new Label("Sales history has not been loaded.");
    private final Button newerSalesButton = new Button("Newer");
    private final Button olderSalesButton = new Button("Older");
    private final Label historyPageLabel = new Label();
    private String invoiceNumber;
    private LocalDateTime invoiceCreatedAt;
    private Invoice completedInvoice;
    private BillingTotals currentTotals;
    private SaleAmounts currentSaleAmounts;
    private SaleRequest pendingRequest;
    private boolean saleOutcomeUncertain;
    private boolean saleInFlight;
    private BigDecimal pendingReceived = ZERO;
    // Fields for sales history recovery workflow and product loading
    private final AtomicBoolean submittingSale = new AtomicBoolean(false);
    private boolean saleOutcomeRequiresVerification;
    private boolean salesHistoryReviewed;
    private boolean salesHistoryLoading;
    private boolean productsLoading;
    private final Set<Integer> viewedHistoryPages = new HashSet<>();
    private int historyPageIndex;
    private int historyTotalPages;
    private static final double pageWidth = INVOICE_PREVIEW_WIDTH;

    public BillingView(BackendApi backendApi) {
        this.backendApi = java.util.Objects.requireNonNull(backendApi);
        initializeView();
    }

    public BillingView() {
        this.backendApi = null;
        initializeView();
    }

    private void initializeView() {
        getStyleClass().add("billing-view");
        setId("billing-root");
        setSpacing(16);
        setPadding(new Insets(28, 30, 34, 30));
        setMinWidth(0);

        getChildren().addAll(createHeader(), createInvoiceBar(), statusMessage,
                createRecoveryPanel(), createWorkspace());
        statusMessage.setId("billing-status");
        VBox.setVgrow(getChildren().get(getChildren().size() - 1), Priority.ALWAYS);

        startNewInvoice();
        configureProducts();
        configureCart();
        configureCheckout();
        updateCart();
        if (backendApi != null) loadProducts();
    }

    private void loadProducts() {
        statusMessage.setText("Loading products…");
        backendApi.listProducts("").whenComplete((loaded, error) -> javafx.application.Platform.runLater(() -> {
            if (error != null) { showStatus(apiMessage(error), true); return; }
            products = loaded.stream().filter(ProductInfo::active).map(info -> {
                BigDecimal price = info.sellingPrice() == null ? BigDecimal.ZERO : info.sellingPrice();
                return new Product(info.id(), info.name(), info.category() == null ? "Uncategorized" : info.category(),
                        info.sku() == null || info.sku().isBlank() ? "ID-" + info.id() : info.sku(), info.unit(), price,
                        info.currentStock() == null ? ZERO : info.currentStock(), ZERO, ZERO);
            }).toList();
            categoryFilter.getItems().setAll("All categories");
            products.stream().map(Product::category).distinct().sorted().forEach(categoryFilter.getItems()::add);
            categoryFilter.getSelectionModel().selectFirst();
            catalogCountLabel.setText(products.size() + " products");
            renderProducts();
            setStatus(products.size() + " products loaded from your shop.", false);
        }));
    }

    private static String apiMessage(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && (cause instanceof java.util.concurrent.CompletionException
                || cause instanceof java.util.concurrent.ExecutionException)) cause = cause.getCause();
        return cause instanceof ApiException api ? "Billing API error (" + api.statusCode() + "): " + api.getMessage()
                : "Billing request failed: " + (cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage());
    }

    private VBox createHeader() {
        Label eyebrow = new Label("SMARTSTOCK  /  POINT OF SALE");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("Billing");
        heading.getStyleClass().add("page-heading");
        Label description = new Label("Search products, build a cart, and prepare a customer invoice.");
        description.getStyleClass().add("page-description");
        return new VBox(7, eyebrow, heading, description);
    }

    private HBox createInvoiceBar() {
        HBox bar = new HBox(12);
        bar.getStyleClass().add("billing-invoice-bar");
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox invoiceDetails = new VBox(4);
        Label invoiceCaption = new Label("CURRENT INVOICE");
        invoiceCaption.getStyleClass().add("billing-meta-caption");
        invoiceNumberLabel.getStyleClass().add("billing-invoice-number");
        invoiceNumberLabel.setId("billing-invoice-number");
        invoiceDateLabel.getStyleClass().add("billing-meta-value");
        invoiceDetails.getChildren().addAll(invoiceCaption, invoiceNumberLabel, invoiceDateLabel);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        newBillButton.getStyleClass().add("billing-secondary-button");
        newBillButton.setOnAction(event -> startNewInvoiceWithConfirmation());
        clearCartButton.getStyleClass().add("billing-danger-button");
        clearCartButton.setOnAction(event -> clearCartWithConfirmation());
        Button historyButton = new Button("Sales history");
        historyButton.setId("billing-sales-history");
        historyButton.getStyleClass().add("billing-secondary-button");
        historyButton.setOnAction(event -> showSalesHistory());
        previewButton.getStyleClass().add("billing-secondary-button");
        previewButton.setId("billing-preview-invoice");
        previewButton.setDisable(true);
        previewButton.setOnAction(event -> {
            if (completedInvoice != null) {
                showInvoicePreview(completedInvoice);
            }
        });
        printButton.getStyleClass().add("billing-secondary-button");
        printButton.setId("billing-print-invoice");
        printButton.setDisable(true);
        printButton.setOnAction(event -> {
            if (completedInvoice != null) {
                printInvoice(completedInvoice);
            }
        });
        bar.getChildren().addAll(invoiceDetails, spacer, historyButton, previewButton, printButton, newBillButton, clearCartButton);
        return bar;
    }

    private SplitPane createWorkspace() {
        SplitPane splitPane = new SplitPane(createCatalog(), createCartPanel());
        splitPane.getStyleClass().add("billing-workspace");
        splitPane.setDividerPositions(0.54);
        splitPane.setPrefHeight(750);
        splitPane.widthProperty().addListener((observable, previous, width) -> {
            splitPane.setOrientation(width.doubleValue() < 900
                    ? Orientation.VERTICAL
                    : Orientation.HORIZONTAL);
            splitPane.setDividerPositions(width.doubleValue() < 900 ? 0.53 : 0.54);
        });
        return splitPane;
    }

    private VBox createRecoveryPanel() {
        recoveryPanel.getStyleClass().add("billing-recovery-panel");
        recoveryPanel.setVisible(false);
        recoveryPanel.setManaged(false);

        Label recoveryTitle = new Label("Sale outcome could not be confirmed");
        recoveryTitle.getStyleClass().add("billing-recovery-title");
        Label recoveryDetail = new Label(
                "Your sale may or may not have been saved. Do not resubmit without checking Sales History first.");
        recoveryDetail.getStyleClass().add("billing-recovery-detail");
        recoveryDetail.setWrapText(true);

        checkHistoryButton.getStyleClass().add("billing-secondary-button");
        checkHistoryButton.setOnAction(event -> loadSalesHistory());

        acknowledgeHistoryButton.getStyleClass().add("billing-danger-button");
        acknowledgeHistoryButton.setDisable(true);
        acknowledgeHistoryButton.setOnAction(event -> acknowledgeHistoryAndStartNewBill());

        HBox historyNav = new HBox(8);
        historyNav.setAlignment(Pos.CENTER_LEFT);
        newerSalesButton.getStyleClass().add("billing-secondary-button");
        newerSalesButton.setOnAction(event -> loadSalesHistory(historyPageIndex - 1));
        olderSalesButton.getStyleClass().add("billing-secondary-button");
        olderSalesButton.setOnAction(event -> loadSalesHistory(historyPageIndex + 1));
        historyPageLabel.getStyleClass().add("billing-muted");
        historyNav.getChildren().addAll(newerSalesButton, historyPageLabel, olderSalesButton);

        salesHistoryList.getStyleClass().add("billing-history-list");
        salesHistoryList.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(SaleInfo sale, boolean empty) {
                super.updateItem(sale, empty);
                setText(empty || sale == null ? null : saleSummary(sale));
            }
        });
        salesHistoryList.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> renderSelectedSaleDetails(selected));
        salesHistoryList.setPrefHeight(160);

        recoveryPanel.getChildren().addAll(recoveryTitle, recoveryDetail,
                new HBox(10, checkHistoryButton, acknowledgeHistoryButton),
                historyStatusLabel, historyNav, salesHistoryList, selectedSaleDetails);
        return recoveryPanel;
    }

    private VBox createCatalog() {
        VBox panel = new VBox(12);
        panel.getStyleClass().add("billing-panel");
        panel.setMinWidth(0);

        HBox heading = new HBox();
        heading.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Product catalog");
        title.getStyleClass().add("billing-panel-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        catalogCountLabel.setText(products.size() + (backendApi == null ? " sample products" : " products"));
        catalogCountLabel.setId("billing-catalog-count");
        catalogCountLabel.getStyleClass().add("billing-muted");
        heading.getChildren().addAll(title, spacer, catalogCountLabel);

        searchField.setPromptText("Search by product name or SKU");
        searchField.setId("billing-product-search");
        searchField.getStyleClass().add("billing-input");
        categoryFilter.getStyleClass().add("billing-input");
        categoryFilter.setMaxWidth(Double.MAX_VALUE);
        HBox filterBar = new HBox(8, searchField, categoryFilter);
        HBox.setHgrow(searchField, Priority.ALWAYS);
        HBox.setHgrow(categoryFilter, Priority.SOMETIMES);

        productGrid.setHgap(10);
        productGrid.setVgap(10);
        productGrid.setPrefTileWidth(190);
        productGrid.setPrefTileHeight(158);
        productGrid.setTileAlignment(Pos.TOP_LEFT);
        ScrollPane productsScroll = new ScrollPane(productGrid);
        productsScroll.getStyleClass().add("billing-products-scroll");
        productsScroll.setFitToWidth(true);
        productsScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        VBox.setVgrow(productsScroll, Priority.ALWAYS);
        panel.getChildren().addAll(heading, filterBar, productsScroll);
        return panel;
    }

    private VBox createCartPanel() {
        VBox panel = new VBox(10);
        panel.getStyleClass().add("billing-panel");
        panel.setMinWidth(0);

        HBox heading = new HBox();
        heading.setAlignment(Pos.CENTER_LEFT);
        Label title = new Label("Current cart");
        title.getStyleClass().add("billing-panel-title");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        cartCountLabel.getStyleClass().add("billing-muted");
        heading.getChildren().addAll(title, spacer, cartCountLabel);

        configureCartColumns();
        cartTable.getStyleClass().addAll("product-table", "billing-cart-table");
        cartTable.setId("billing-cart-table");
        cartTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        cartTable.setPlaceholder(new Label("Your cart is empty. Add products to begin."));
        cartTable.setPrefHeight(265);
        cartTable.setMinHeight(190);
        VBox.setVgrow(cartTable, Priority.ALWAYS);

        VBox summary = createSummary();
        panel.getChildren().addAll(heading, cartTable, summary);
        return panel;
    }

    private void configureProducts() {
        categoryFilter.getItems().setAll("All categories");
        categoryFilter.getSelectionModel().selectFirst();
        searchField.textProperty().addListener((observable, previous, value) -> renderProducts());
        categoryFilter.valueProperty().addListener((observable, previous, value) -> renderProducts());
        renderProducts();
    }

    private void renderProducts() {
        if (productsLoading) {
            productGrid.getChildren().setAll(new Label("Loading products…"));
            return;
        }
        String query = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedCategory = categoryFilter.getValue();
        List<Product> matches = products.stream()
                .filter(product -> selectedCategory == null
                        || "All categories".equals(selectedCategory)
                        || product.category().equals(selectedCategory))
                .filter(product -> query.isBlank()
                        || product.name().toLowerCase(Locale.ROOT).contains(query)
                        || product.sku().toLowerCase(Locale.ROOT).contains(query)
                        || Long.toString(product.id()).equals(query))
                .toList();
        productGrid.getChildren().setAll(matches.stream().map(this::createProductCard).toList());
        if (matches.isEmpty()) {
            Label emptyState = new Label(products.isEmpty() ? "No active products are available." : "No products match your search.");
            emptyState.getStyleClass().add("billing-empty-state");
            productGrid.getChildren().add(emptyState);
        }
    }

    private VBox createProductCard(Product product) {
        VBox card = new VBox(6);
        card.getStyleClass().add("billing-product-card");
        card.setPrefWidth(190);
        card.setMinWidth(150);

        Label category = new Label(product.category().toUpperCase(Locale.ROOT));
        category.getStyleClass().add("billing-product-category");
        Label name = new Label(product.name());
        name.getStyleClass().add("billing-product-name");
        name.setWrapText(true);
        Label sku = new Label("SKU " + product.sku());
        sku.getStyleClass().add("billing-product-sku");

        HBox priceRow = new HBox();
        priceRow.setAlignment(Pos.CENTER_LEFT);
        Label price = new Label(product.sellingPrice().signum() > 0
                ? formatCurrency(product.sellingPrice()) : "Price needs confirmation");
        price.getStyleClass().add("billing-product-price");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label stock = new Label("Stock " + product.availableStock().stripTrailingZeros().toPlainString()
                + " " + product.unit());
        stock.getStyleClass().add(product.availableStock().compareTo(BigDecimal.valueOf(5)) <= 0
                ? "billing-stock-low"
                : "billing-stock-normal");
        priceRow.getChildren().addAll(price, spacer, stock);

        Button addButton = new Button(product.availableStock().signum() == 0 ? "Out of stock" : "+ Add to cart");
        addButton.setId("billing-add-product-" + product.id());
        addButton.getStyleClass().add("billing-add-button");
        addButton.setId("billing-add-product-" + product.id());
        addButton.setMaxWidth(Double.MAX_VALUE);
        addButton.setDisable(product.availableStock().signum() == 0 || completedInvoice != null
                || submittingSale.get() || saleOutcomeRequiresVerification);
        addButton.setOnAction(event -> addProduct(product));
        VBox.setVgrow(addButton, Priority.ALWAYS);
        card.getChildren().addAll(category, name, sku, priceRow, addButton);
        return card;
    }

    private void configureCart() {
        configureCartColumns();
        cartTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private void configureCartColumns() {
        TableColumn<CartItem, CartItem> productColumn = new TableColumn<>("Product");
        productColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        productColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(CartItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    Label name = new Label(item.product().name());
                    name.getStyleClass().add("billing-cart-product-name");
                    Label sku = new Label(item.product().sku());
                    sku.getStyleClass().add("billing-product-sku");
                    setGraphic(new VBox(3, name, sku));
                }
            }
        });
        productColumn.setPrefWidth(150);

        TableColumn<CartItem, String> priceColumn = textColumn("Unit", item -> formatCurrency(item.product().sellingPrice()));
        priceColumn.setPrefWidth(76);

        TableColumn<CartItem, CartItem> quantityColumn = new TableColumn<>("Qty");
        quantityColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        quantityColumn.setCellFactory(column -> new TableCell<>() {
            private final Button decrease = new Button("−");
            private final TextField quantity = new TextField();
            private final Button increase = new Button("+");
            private final HBox controls = new HBox(3, decrease, quantity, increase);

            {
                controls.setAlignment(Pos.CENTER);
                decrease.getStyleClass().add("billing-quantity-button");
                increase.getStyleClass().add("billing-quantity-button");
                quantity.getStyleClass().add("billing-quantity-input");
                quantity.setPrefColumnCount(3);
                quantity.setPrefWidth(43);
                quantity.setOnAction(event -> commitQuantity(getItem(), quantity.getText()));
                quantity.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
                    if (wasFocused && !isFocused) {
                        commitQuantity(getItem(), quantity.getText());
                    }
                });
                decrease.setOnAction(event -> changeQuantity(getItem(), BigDecimal.ONE.negate()));
                increase.setOnAction(event -> changeQuantity(getItem(), BigDecimal.ONE));
            }

            @Override
            protected void updateItem(CartItem item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setGraphic(null);
                } else {
                    quantity.setId("billing-quantity-" + item.product().id());
                    increase.setId("billing-quantity-increase-" + item.product().id());
                    decrease.setId("billing-quantity-decrease-" + item.product().id());
                    quantity.setText(item.quantity().stripTrailingZeros().toPlainString());
                    setGraphic(controls);
                }
            }
        });
        quantityColumn.setPrefWidth(125);

        TableColumn<CartItem, String> discountColumn = textColumn(
                "Disc.", item -> formatCurrency(totalDiscountFor(item)));
        discountColumn.setPrefWidth(60);

        TableColumn<CartItem, String> subtotalColumn = textColumn("Subtotal", item -> {
            BigDecimal amount = item.product().sellingPrice().multiply(item.quantity());
            return formatCurrency(amount.setScale(2, java.math.RoundingMode.HALF_UP));
        });
        subtotalColumn.setPrefWidth(90);

        TableColumn<CartItem, CartItem> removeColumn = new TableColumn<>("");
        removeColumn.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        removeColumn.setCellFactory(column -> new TableCell<>() {
            private final Button remove = new Button("X");

            {
                remove.getStyleClass().add("billing-remove-button");
                remove.setOnAction(event -> {
                    CartItem item = getItem();
                    if (item != null && completedInvoice == null) {
                        billingService.removeProduct(item.product().id());
                        updateCart();
                    }
                });
            }

            @Override
            protected void updateItem(CartItem item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty || item == null ? null : remove);
            }
        });
        removeColumn.setPrefWidth(43);

        cartTable.getColumns().setAll(
                productColumn, priceColumn, quantityColumn, discountColumn, subtotalColumn, removeColumn);
    }

    private TableColumn<CartItem, String> textColumn(
            String title,
            java.util.function.Function<CartItem, String> value) {
        TableColumn<CartItem, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        return column;
    }

    private VBox createSummary() {
        VBox summary = new VBox(6);
        summary.getStyleClass().add("billing-summary");
        summary.getChildren().addAll(
                summaryRow("Subtotal", subtotalValue),
                summaryRow("Discount", discountValue),
                summaryRow("Taxable amount", taxableValue),
                taxBreakdown,
                summaryRow("Tax total", taxValue),
                summaryRow("Amount due", totalValue, true));

        HBox discountRow = new HBox(10);
        discountRow.setAlignment(Pos.CENTER_LEFT);
        Label discountLabel = new Label("Bill discount (%)");
        discountLabel.getStyleClass().add("billing-summary-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        billDiscountField.getStyleClass().add("billing-input");
        billDiscountField.setId("billing-discount-rate");
        billDiscountField.setPrefWidth(82);
        billDiscountField.setAlignment(Pos.CENTER_RIGHT);
        billDiscountField.textProperty().addListener((observable, previous, value) -> updateCart());
        discountRow.getChildren().addAll(discountLabel, spacer, billDiscountField);

        HBox taxRow = new HBox(10);
        taxRow.setAlignment(Pos.CENTER_LEFT);
        Label taxLabel = new Label("Tax rate (%)");
        taxLabel.getStyleClass().add("billing-summary-label");
        Region taxSpacer = new Region();
        HBox.setHgrow(taxSpacer, Priority.ALWAYS);
        taxRateField.setPromptText("Required");
        taxRateField.setId("billing-tax-rate");
        taxRateField.getStyleClass().add("billing-input");
        taxRateField.setPrefWidth(82);
        taxRateField.setAlignment(Pos.CENTER_RIGHT);
        taxRateField.textProperty().addListener((observable, previous, value) -> updateCart());
        taxRow.getChildren().addAll(taxLabel, taxSpacer, taxRateField);

        HBox paymentRow = new HBox(10);
        paymentRow.setAlignment(Pos.CENTER_LEFT);
        Label paymentLabel = new Label("Payment");
        paymentLabel.getStyleClass().add("billing-summary-label");
        paymentMethod.setValue(PaymentMethod.CASH);
        paymentMethod.getStyleClass().add("billing-input");
        paymentMethod.setPrefWidth(100);
        paymentMethod.valueProperty().addListener((observable, previous, value) -> updateChange());
        Region paymentSpacer = new Region();
        HBox.setHgrow(paymentSpacer, Priority.ALWAYS);
        paymentRow.getChildren().addAll(paymentLabel, paymentSpacer, paymentMethod);

        HBox receivedRow = new HBox(10);
        receivedRow.setAlignment(Pos.CENTER_LEFT);
        Label receivedLabel = new Label("Amount received");
        receivedLabel.getStyleClass().add("billing-summary-label");
        Region receivedSpacer = new Region();
        HBox.setHgrow(receivedSpacer, Priority.ALWAYS);
        amountReceivedField.getStyleClass().add("billing-input");
        amountReceivedField.setId("billing-amount-received");
        amountReceivedField.setPrefWidth(112);
        amountReceivedField.setAlignment(Pos.CENTER_RIGHT);
        amountReceivedField.textProperty().addListener((observable, previous, value) -> updateChange());
        receivedRow.getChildren().addAll(receivedLabel, receivedSpacer, amountReceivedField);
        HBox changeRow = summaryRow("Change due", changeValue);

        completeSaleButton.getStyleClass().add("billing-complete-button");
        completeSaleButton.setId("billing-complete-sale");
        completeSaleButton.setMaxWidth(Double.MAX_VALUE);
        completeSaleButton.setOnAction(event -> completeSale());
        Label prototypeNote = new Label(backendApi == null
                ? "Prototype only - no payment is processed or saved."
                : "Sales are saved to your authenticated SmartStock account.");
        prototypeNote.getStyleClass().add("billing-prototype-note");
        prototypeNote.setWrapText(true);

        summary.getChildren().addAll(
                discountRow, taxRow, paymentRow, receivedRow, changeRow, completeSaleButton, prototypeNote);
        return summary;
    }

    private HBox summaryRow(String title, Label value) {
        return summaryRow(title, value, false);
    }

    private HBox summaryRow(String title, Label value, boolean prominent) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Label label = new Label(title);
        label.getStyleClass().add(prominent ? "billing-total-label" : "billing-summary-label");
        value.getStyleClass().add(prominent ? "billing-total-value" : "billing-summary-value");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(label, spacer, value);
        return row;
    }

    private void configureCheckout() {
        paymentMethod.setValue(PaymentMethod.CASH);
    }

    private BigDecimal totalDiscountFor(CartItem item) {
        if (currentTotals == null) {
            return ZERO;
        }
        return currentTotals.items().stream()
                .filter(invoiceItem -> invoiceItem.product().id() == item.product().id())
                .map(InvoiceItem::totalDiscount)
                .findFirst()
                .orElse(ZERO);
    }

    private BigDecimal readTaxRate() {
        if (taxRateField.getText() == null || taxRateField.getText().isBlank()) {
            throw new IllegalArgumentException("Enter the tax rate to apply to this sale.");
        }
        BigDecimal rate = new BigDecimal(taxRateField.getText().trim());
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Tax rate must be between 0 and 100%.");
        }
        return rate;
    }

    private boolean taxRateValid() {
        try { readTaxRate(); return true; } catch (RuntimeException ignored) { return false; }
    }

    private void addProduct(Product product) {
        if (completedInvoice != null || saleOutcomeUncertain || saleInFlight) {
            return;
        }
        if (backendApi != null && (product.sellingPrice() == null || product.sellingPrice().signum() <= 0)) {
            TextField priceField = new TextField();
            priceField.setPromptText("Selling price");
            Dialog<ButtonType> dialog = new Dialog<>();
            dialog.setTitle("Confirm selling price");
            dialog.setHeaderText("No valid selling price is saved for " + product.name());
            dialog.getDialogPane().setContent(new VBox(8, new Label("Enter the price for this sale:"), priceField));
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
            if (dialog.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
            try {
                BigDecimal confirmedPrice = new BigDecimal(priceField.getText().trim());
                if (confirmedPrice.signum() <= 0) throw new IllegalArgumentException();
                product = new Product(product.id(), product.name(), product.category(), product.sku(), product.unit(),
                        confirmedPrice, product.availableStock(), ZERO, ZERO);
            } catch (RuntimeException invalid) {
                showStatus("Enter a valid selling price greater than zero.", true);
                return;
            }
        }
        try {
            if (product.sellingPrice().signum() <= 0) {
                TextInputDialog priceDialog = new TextInputDialog();
                priceDialog.setTitle("Confirm selling price");
                priceDialog.setHeaderText("Enter the owner-confirmed selling price for " + product.name());
                priceDialog.setContentText("Selling price:");
                var entered = priceDialog.showAndWait();
                if (entered.isEmpty()) return;
                BigDecimal confirmedPrice = new BigDecimal(entered.get().trim());
                if (confirmedPrice.signum() <= 0) throw new IllegalArgumentException("Selling price must be greater than zero.");
                product = new Product(product.id(), product.name(), product.category(), product.sku(), product.unit(),
                        confirmedPrice, product.availableStock(), ZERO, ZERO);
                Product confirmedProduct = product;
                products.replaceAll(candidate -> candidate.id() == confirmedProduct.id() ? confirmedProduct : candidate);
            }
            billingService.addProduct(product);
            setStatus(product.name() + " added to the cart.", false);
            updateCart();
        } catch (NumberFormatException exception) {
            showStatus("Enter a valid selling price.", true);
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage(), true);
        }
    }

    private void changeQuantity(CartItem item, BigDecimal amount) {
        if (item == null || completedInvoice != null) {
            return;
        }
        try {
            BigDecimal nextQuantity = item.quantity().add(amount);
            if (nextQuantity.signum() <= 0) {
                billingService.removeProduct(item.product().id());
            } else {
                billingService.setQuantity(item.product(), nextQuantity);
            }
            updateCart();
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage(), true);
        }
    }

    private void commitQuantity(CartItem item, String input) {
        if (item == null || completedInvoice != null) {
            return;
        }
        try {
            BigDecimal quantity = new BigDecimal(input.trim());
            billingService.setQuantity(item.product(), quantity);
            updateCart();
            setStatus("Quantity updated.", false);
        } catch (NumberFormatException exception) {
            showStatus("Enter a valid quantity greater than zero.", true);
            cartTable.refresh();
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage(), true);
            cartTable.refresh();
        }
    }

    private void updateCart() {
        cartItems.setAll(billingService.cartItems());
        cartCountLabel.setText(cartItems.size() + (cartItems.size() == 1 ? " item" : " items"));
        boolean discountValid = true;
        if (cartItems.isEmpty()) {
            currentTotals = null;
            currentSaleAmounts = null;
            subtotalValue.setText(formatCurrency(ZERO));
            discountValue.setText(formatCurrency(ZERO));
            taxableValue.setText(formatCurrency(ZERO));
            taxValue.setText(formatCurrency(ZERO));
            totalValue.setText(formatCurrency(ZERO));
            taxBreakdown.getChildren().setAll(new Label("Tax: —"));
        completeSaleButton.setDisable(true);
        } else {
            try {
                BigDecimal discount = readBillDiscount();
                currentTotals = billingService.summarize(discount, backendApi == null ? null : readTaxRate());
                if (backendApi == null) {
                    currentSaleAmounts = null;
                    subtotalValue.setText(formatCurrency(currentTotals.subtotal()));
                    discountValue.setText(formatCurrency(currentTotals.discount()));
                    taxableValue.setText(formatCurrency(currentTotals.taxableAmount()));
                    taxValue.setText(formatCurrency(currentTotals.tax()));
                    totalValue.setText(formatCurrency(currentTotals.grandTotal()));
                    updateTaxBreakdown(currentTotals.taxByRate());
                } else {
                    BigDecimal taxRate = readTaxRate();
                    currentSaleAmounts = billingService.saleAmounts(discount, taxRate);
                    subtotalValue.setText(formatCurrency(currentSaleAmounts.subtotal()));
                    discountValue.setText(formatCurrency(currentSaleAmounts.discountAmount()));
                    taxableValue.setText(formatCurrency(currentSaleAmounts.taxableAmount()));
                    taxValue.setText(formatCurrency(currentSaleAmounts.taxAmount()));
                    totalValue.setText(formatCurrency(currentSaleAmounts.grandTotal()));
                    updateTaxBreakdown(Map.of(taxRate, currentSaleAmounts.taxAmount()));
                }
            } catch (IllegalArgumentException exception) {
                discountValid = false;
                currentTotals = null;
                currentSaleAmounts = null;
                subtotalValue.setText("—");
                discountValue.setText("—");
                taxableValue.setText("—");
                taxValue.setText("—");
                totalValue.setText("—");
                showStatus(exception.getMessage() == null ? "Enter valid billing rates." : exception.getMessage(), true);
                taxBreakdown.getChildren().setAll(new Label("Tax by product rate: —"));
            }
            completeSaleButton.setDisable(!discountValid || completedInvoice != null || saleOutcomeUncertain
                    || saleInFlight || (backendApi != null && !taxRateValid()));
        }
        boolean active = completedInvoice == null;
        billDiscountField.setDisable(!active || saleOutcomeUncertain || saleInFlight);
        taxRateField.setDisable(backendApi == null || !active || saleOutcomeUncertain || saleInFlight);
        cartTable.setDisable(!active || saleOutcomeUncertain || saleInFlight);
        clearCartButton.setDisable(!active || saleOutcomeUncertain || saleInFlight);
        paymentMethod.setDisable(!active);
        amountReceivedField.setDisable(!active || paymentMethod.getValue() != PaymentMethod.CASH);
        recoveryPanel.setVisible(saleOutcomeRequiresVerification);
        recoveryPanel.setManaged(saleOutcomeRequiresVerification);
        checkHistoryButton.setDisable(salesHistoryLoading || !saleOutcomeRequiresVerification);
        acknowledgeHistoryButton.setDisable(!saleOutcomeRequiresVerification || !salesHistoryReviewed
                || salesHistoryLoading);
        cartTable.refresh();
        renderProducts();
        updateChange();
    }

    private void loadSalesHistory() {
        if (!saleOutcomeRequiresVerification || salesHistoryLoading) return;
        viewedHistoryPages.clear();
        loadSalesHistory(0);
    }

    private void loadSalesHistory(int pageIndex) {
        if (!saleOutcomeRequiresVerification || salesHistoryLoading || pageIndex < 0
                || (historyTotalPages > 0 && pageIndex >= historyTotalPages)) return;
        viewedHistoryPages.remove(pageIndex);
        salesHistoryLoading = true;
        salesHistoryReviewed = false;
        acknowledgeHistoryButton.setDisable(true);
        checkHistoryButton.setDisable(true);
        newerSalesButton.setDisable(true);
        olderSalesButton.setDisable(true);
        salesHistoryList.getItems().clear();
        historyStatusLabel.setText("Loading saved sales…");
        try {
            backendApi.listSales(pageIndex, 100).whenComplete((page, error) -> Platform.runLater(() -> {
                salesHistoryLoading = false;
                checkHistoryButton.setDisable(false);
                if (error != null) {
                    historyStatusLabel.setText("Could not load Sales History. " + apiMessage(error));
                    renderHistoryPageNavigation();
                    return;
                }
                if (page == null || page.content() == null || page.totalElements() < 0 || page.totalPages() < 0
                        || page.number() != pageIndex
                        || (page.totalElements() == 0 && (!page.content().isEmpty() || page.totalPages() != 0))
                        || (page.totalElements() > 0
                                && (page.totalPages() == 0 || page.content().isEmpty() || pageIndex >= page.totalPages()))
                        || page.size() <= 0
                        || (page.totalElements() > 0 && page.totalPages()
                                != (page.totalElements() + page.size() - 1) / page.size())
                        || page.content().stream().anyMatch(sale -> !isValidHistorySale(sale))) {
                    historyStatusLabel.setText("Sales History returned incomplete data. Retry the history check.");
                    acknowledgeHistoryButton.setDisable(true);
                    renderHistoryPageNavigation();
                    return;
                }
                List<SaleInfo> sales = page.content();
                salesHistoryList.getItems().setAll(sales);
                if (sales.isEmpty()) {
                    salesHistoryList.getSelectionModel().clearSelection();
                } else {
                    salesHistoryList.getSelectionModel().selectFirst();
                }
                historyPageIndex = pageIndex;
                historyTotalPages = page.totalPages();
                if (historyTotalPages == 0) {
                    viewedHistoryPages.clear();
                } else {
                    viewedHistoryPages.add(pageIndex);
                }
                salesHistoryReviewed = historyTotalPages == 0
                        || viewedHistoryPages.size() >= historyTotalPages;
                renderHistoryPageNavigation();
                historyStatusLabel.setText(sales.isEmpty()
                        ? "No saved sales on this page. " + historyReviewInstruction()
                        : "Showing " + sales.size() + " sales on this page. " + historyReviewInstruction());
                acknowledgeHistoryButton.setDisable(!salesHistoryReviewed);
            }));
        } catch (RuntimeException exception) {
            salesHistoryLoading = false;
            checkHistoryButton.setDisable(false);
            historyStatusLabel.setText("Could not load Sales History. " + apiMessage(exception));
            renderHistoryPageNavigation();
        }
    }

    private String historyReviewInstruction() {
        if (historyTotalPages == 0) return "Review the empty history result before continuing.";
        return viewedHistoryPages.size() >= historyTotalPages
                ? "You have viewed all " + historyTotalPages + " history page(s)."
                : "Viewed page " + (historyPageIndex + 1) + " of " + historyTotalPages
                        + ". Visit every page before starting a fresh bill.";
    }

    private static boolean isValidHistorySale(SaleInfo sale) {
        if (sale == null || sale.id() == null || sale.id() <= 0 || sale.soldAt() == null
                || sale.subtotal() == null || sale.discountAmount() == null || sale.taxRate() == null
                || sale.taxAmount() == null || sale.totalAmount() == null || sale.items() == null
                || sale.items().isEmpty()) return false;
        if (sale.subtotal().signum() < 0 || sale.discountAmount().signum() < 0
                || sale.taxRate().signum() < 0 || sale.taxAmount().signum() < 0
                || sale.totalAmount().signum() < 0 || sale.discountAmount().compareTo(sale.subtotal()) > 0) {
            return false;
        }
        BigDecimal subtotal = ZERO;
        int expectedLineNumber = 1;
        for (SaleInfo.Item item : sale.items()) {
            if (item == null || item.productId() == null || item.productId() <= 0
                    || item.lineNumber() != expectedLineNumber++ || item.productName() == null
                    || item.productName().isBlank() || item.quantity() == null || item.quantity().signum() <= 0
                    || item.unit() == null || item.unit().isBlank() || item.unitPrice() == null
                    || item.unitPrice().signum() < 0 || item.lineTotal() == null || item.lineTotal().signum() < 0) {
                return false;
            }
            BigDecimal expectedLineTotal = item.quantity().multiply(item.unitPrice())
                    .setScale(4, RoundingMode.HALF_UP);
            if (item.lineTotal().compareTo(expectedLineTotal) != 0) return false;
            subtotal = subtotal.add(item.lineTotal());
        }
        if (subtotal.compareTo(sale.subtotal()) != 0) return false;
        BigDecimal taxable = sale.subtotal().subtract(sale.discountAmount());
        BigDecimal expectedTax = taxable.multiply(sale.taxRate())
                .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
        BigDecimal expectedTotal = taxable.add(expectedTax).setScale(4, RoundingMode.HALF_UP);
        return sale.taxAmount().compareTo(expectedTax) == 0
                && sale.totalAmount().compareTo(expectedTotal) == 0;
    }

    private void renderSelectedSaleDetails(SaleInfo sale) {
        if (sale == null) {
            selectedSaleDetails.getChildren().setAll(new Label("Select a sale to review its saved details."));
            return;
        }
        String date = sale.soldAt() == null ? "Unavailable"
                : sale.soldAt().atZone(java.time.ZoneId.systemDefault()).format(INVOICE_DATE_FORMAT);
        List<javafx.scene.Node> details = new ArrayList<>();
        details.add(new Label("Sale ID: " + displayValue(sale.id())));
        details.add(new Label("Sale date and time: " + date));
        details.add(new Label("Products"));
        if (sale.items() == null || sale.items().isEmpty()) {
            details.add(new Label("Line items: Unavailable"));
        } else {
            sale.items().forEach(item -> {
                if (item == null) {
                    details.add(new Label("Line item: Unavailable"));
                } else {
                    String productName = displayValue(item.productName());
                    String quantity = item.quantity() == null
                            ? "Unavailable" : item.quantity().stripTrailingZeros().toPlainString();
                    details.add(new Label("Product: " + productName));
                    details.add(new Label("Quantity: " + quantity + " " + displayValue(item.unit())));
                    details.add(new Label("Unit price: " + displayAmount(item.unitPrice())));
                    details.add(new Label("Line total: " + displayAmount(item.lineTotal())));
                }
            });
        }
        details.add(new Label("Subtotal: " + displayAmount(sale.subtotal())));
        details.add(new Label("Discount: " + displayAmount(sale.discountAmount())));
        details.add(new Label("Tax (" + displayPercentage(sale.taxRate()) + "): "
                + displayAmount(sale.taxAmount())));
        details.add(new Label("Grand total: " + displayAmount(sale.totalAmount())));
        details.add(new Label("Payment method: " + displayValue(sale.paymentMethod())));
        selectedSaleDetails.getChildren().setAll(details);
    }

    private static String displayValue(Object value) {
        return value == null || value.toString().isBlank() ? "Unavailable" : value.toString();
    }

    private static String displayAmount(BigDecimal value) {
        return value == null ? "Unavailable" : "₹" + value.toPlainString();
    }

    private static String displayPercentage(BigDecimal value) {
        return value == null ? "Unavailable" : value.stripTrailingZeros().toPlainString() + "%";
    }

    private void renderHistoryPageNavigation() {
        newerSalesButton.setDisable(salesHistoryLoading || historyPageIndex <= 0);
        olderSalesButton.setDisable(salesHistoryLoading || historyTotalPages == 0
                || historyPageIndex >= historyTotalPages - 1);
        historyPageLabel.setText(historyTotalPages == 0 ? "No pages"
                : "Page " + (historyPageIndex + 1) + " of " + historyTotalPages);
    }

    private void acknowledgeHistoryAndStartNewBill() {
        if (!saleOutcomeRequiresVerification || !salesHistoryReviewed || salesHistoryLoading) return;
        saleOutcomeRequiresVerification = false;
        salesHistoryReviewed = false;
        viewedHistoryPages.clear();
        historyPageIndex = 0;
        historyTotalPages = 0;
        salesHistoryList.getItems().clear();
        historyStatusLabel.setText("Sales History reviewed.");
        startNewInvoice();
        updateCart();
        setStatus("Sales History reviewed. Started a fresh bill; the uncertain sale was not retried.", false);
        loadProducts();
    }

    private BigDecimal readBillDiscount() {
        String text = billDiscountField.getText() == null ? "" : billDiscountField.getText().trim();
        BigDecimal discount = text.isEmpty() ? ZERO : new BigDecimal(text);
        if (discount.signum() < 0 || discount.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Bill discount must be between 0 and 100.");
        }
        return discount;
    }

    private void updateTaxBreakdown(Map<BigDecimal, BigDecimal> taxes) {
        TreeMap<BigDecimal, BigDecimal> sortedTaxes = new TreeMap<>(Comparator.naturalOrder());
        sortedTaxes.putAll(taxes);
        taxBreakdown.getChildren().setAll(sortedTaxes.entrySet().stream()
                .map(entry -> summaryRow(
                        "Tax (" + entry.getKey().stripTrailingZeros().toPlainString() + "%)",
                        new Label(formatCurrency(entry.getValue()))))
                .toList());
        taxBreakdown.getChildren().forEach(row -> row.getStyleClass().add("billing-tax-row"));
    }

    private void updateChange() {
        if (currentTotals == null || (backendApi != null && currentSaleAmounts == null)) {
            changeValue.setText("—");
            return;
        }
        BigDecimal due = backendApi == null ? currentTotals.grandTotal() : currentSaleAmounts.grandTotal();
        if (paymentMethod.getValue() != PaymentMethod.CASH) {
            amountReceivedField.setText(due.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString());
            amountReceivedField.setDisable(completedInvoice != null);
            changeValue.setText(formatCurrency(ZERO));
            return;
        }
        try {
            String input = amountReceivedField.getText() == null ? "" : amountReceivedField.getText().trim();
            if (input.isEmpty()) {
                changeValue.setText("—");
                return;
            }
            BigDecimal received = new BigDecimal(input);
            BigDecimal change = received.subtract(due);
            changeValue.setText(change.signum() < 0
                    ? "Amount due " + formatCurrency(change.abs())
                    : formatCurrency(change));
        } catch (NumberFormatException exception) {
            changeValue.setText("Enter a valid amount");
        }
    }

    private void completeSale() {
        if (completedInvoice != null || currentTotals == null || saleOutcomeUncertain || saleInFlight) {
            return;
        }
        try {
            BigDecimal due = backendApi == null ? currentTotals.grandTotal() : currentSaleAmounts.grandTotal();
            BigDecimal received = paymentMethod.getValue() == PaymentMethod.CASH
                    ? new BigDecimal(amountReceivedField.getText().trim())
                    : due;
            if (paymentMethod.getValue() == PaymentMethod.CASH) {
                BillingService.validatePaymentAmount(received, due);
            }
            if (backendApi == null) {
                completedInvoice = billingService.createInvoice(invoiceNumber, invoiceCreatedAt,
                        readBillDiscount(), paymentMethod.getValue(), received);
                previewButton.setDisable(false);
                printButton.setDisable(false);
                setStatus("Prototype invoice is ready to preview or print.", false);
                updateCart();
                showInvoicePreview(completedInvoice);
                return;
            }
            BigDecimal discountRate = readBillDiscount();
            BigDecimal taxRate = readTaxRate();
            List<SaleRequest.Item> requestItems = billingService.cartItems().stream()
                    .map(item -> new SaleRequest.Item(item.product().id(), item.quantity(), item.product().sellingPrice()))
                    .toList();
            pendingReceived = received;
            currentSaleAmounts = billingService.saleAmounts(discountRate, taxRate);
            pendingRequest = new SaleRequest(requestItems, currentSaleAmounts.discountAmount(), taxRate,
                    paymentMethod.getValue().name());
            saleInFlight = true;
            completeSaleButton.setDisable(true);
            backendApi.createSale(pendingRequest).whenComplete((sale, error) -> javafx.application.Platform.runLater(() -> {
                saleInFlight = false;
                if (error != null) {
                    if (isDefinitiveRejection(error)) {
                        pendingRequest = null;
                        setStatus(apiMessage(error), true);
                    } else {
                        saleOutcomeUncertain = true;
                        setStatus("Sale outcome is uncertain. Do not resubmit; inspect Sales history first. " + apiMessage(error), true);
                    }
                } else {
                    try {
                        if (!matchesPendingSale(sale)) {
                            saleOutcomeUncertain = true;
                            setStatus("The backend response does not match the submitted sale. Do not resubmit; inspect Sales history.", true);
                            updateCart();
                            return;
                        }
                        completedInvoice = invoiceFromSale(sale, pendingReceived, paymentMethod.getValue());
                        showPersistedInvoiceIdentity();
                        pendingRequest = null;
                        billingService.clearCart();
                        previewButton.setDisable(false);
                        printButton.setDisable(false);
                        setStatus("Sale saved. Invoice uses the persisted sale record.", false);
                        updateCart();
                        loadProducts();
                        showInvoicePreview(completedInvoice);
                    } catch (RuntimeException invalidResponse) {
                        saleOutcomeUncertain = true;
                        setStatus("The backend response could not verify the sale. Do not resubmit; inspect Sales history.", true);
                        updateCart();
                    }
                }
                updateCart();
            }));
        } catch (NumberFormatException exception) {
            submittingSale.set(false);
            showStatus("Enter a valid amount received.", true);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            submittingSale.set(false);
            showStatus(exception.getMessage(), true);
        }
    }

    private static boolean isDefinitiveRejection(Throwable error) {
        Throwable cause = error;
        while (cause.getCause() != null && cause instanceof java.util.concurrent.CompletionException) cause = cause.getCause();
        return cause instanceof ApiException api && api.statusCode() >= 400 && api.statusCode() < 500;
    }

    private Invoice invoiceFromSale(SaleInfo sale, BigDecimal received, PaymentMethod method) {
        if (sale == null || sale.id() == null || sale.soldAt() == null || sale.items() == null || sale.items().isEmpty()
                || sale.subtotal() == null || sale.discountAmount() == null || sale.taxRate() == null
                || sale.taxAmount() == null || sale.totalAmount() == null || sale.paymentMethod() == null) {
            throw new IllegalArgumentException("Incomplete sale response.");
        }
        PaymentMethod persistedMethod = PaymentMethod.valueOf(sale.paymentMethod().trim().toUpperCase(Locale.ROOT));
        if (method != persistedMethod) throw new IllegalArgumentException("Persisted payment method does not match.");
        BigDecimal subtotal = sale.subtotal().setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal discount = sale.discountAmount().setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal tax = sale.taxAmount().setScale(2, java.math.RoundingMode.HALF_UP);
        BigDecimal total = sale.totalAmount().setScale(2, java.math.RoundingMode.HALF_UP);
        if (subtotal.subtract(discount).add(tax).subtract(total).abs().compareTo(new BigDecimal("0.01")) > 0) {
            throw new IllegalArgumentException("Persisted totals do not reconcile.");
        }
        BigDecimal lineSubtotalSum = sale.items().stream().map(SaleInfo.Item::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (lineSubtotalSum.subtract(sale.subtotal()).abs().compareTo(new BigDecimal("0.0001")) > 0) {
            throw new IllegalArgumentException("Persisted lines do not reconcile.");
        }
        List<InvoiceItem> lines = new java.util.ArrayList<>();
        BigDecimal discountAllocated = ZERO, taxAllocated = ZERO;
        for (int i = 0; i < sale.items().size(); i++) {
            SaleInfo.Item line = sale.items().get(i);
            BigDecimal lineAmount = line.lineTotal().setScale(2, java.math.RoundingMode.HALF_UP);
            BigDecimal lineDiscount = i == sale.items().size() - 1 ? discount.subtract(discountAllocated)
                    : (sale.subtotal().signum() == 0 ? ZERO : discount.multiply(line.lineTotal())
                    .divide(sale.subtotal(), 2, java.math.RoundingMode.HALF_UP));
            BigDecimal taxable = lineAmount.subtract(lineDiscount);
            BigDecimal lineTax = i == sale.items().size() - 1 ? tax.subtract(taxAllocated)
                    : (sale.subtotal().subtract(sale.discountAmount()).signum() == 0 ? ZERO
                    : tax.multiply(taxable).divide(sale.subtotal().subtract(sale.discountAmount()), 2, java.math.RoundingMode.HALF_UP));
            discountAllocated = discountAllocated.add(lineDiscount); taxAllocated = taxAllocated.add(lineTax);
            Product product = new Product(line.productId(), line.productName(), "Sales history", "SALE-" + line.productId(),
                    line.unit(), line.unitPrice(), line.quantity(), sale.taxRate(), ZERO);
            lines.add(new InvoiceItem(product, line.quantity(), line.unitPrice(), lineAmount, lineDiscount, ZERO,
                    taxable, sale.taxRate(), lineTax, taxable.add(lineTax)));
        }
        BigDecimal change = received == null ? null
                : received.subtract(total).max(ZERO).setScale(2, java.math.RoundingMode.HALF_UP);
        return new Invoice("SS-SALE-" + sale.id(), LocalDateTime.ofInstant(sale.soldAt(), java.time.ZoneId.systemDefault()),
                lines, subtotal, discount, subtotal.subtract(discount), tax, total, persistedMethod, received,
                change);
    }

    private void startNewInvoiceWithConfirmation() {
        if (saleOutcomeUncertain || saleInFlight) {
            showStatus("Verify the previous sale in Sales history before starting another bill.", true);
            return;
        }
        if (!cartItems.isEmpty() && completedInvoice == null) {
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
            confirmation.setTitle("Start a new bill");
            confirmation.setHeaderText("Clear the current cart?");
            confirmation.setContentText("Items in this draft invoice will be removed.");
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                return;
            }
        }
        startNewInvoice();
        updateCart();
        setStatus("Started a new invoice.", false);
    }

    private void startNewInvoice() {
        billingService.clearCart();
        completedInvoice = null;
        invoiceCreatedAt = LocalDateTime.now();
        invoiceNumber = "Draft";
        invoiceNumberLabel.setText(invoiceNumber);
        invoiceDateLabel.setText(invoiceCreatedAt.format(INVOICE_DATE_FORMAT));
        billDiscountField.setText("0");
        amountReceivedField.setText("0.00");
        previewButton.setDisable(true);
        printButton.setDisable(true);
        clearCartButton.setDisable(false);
    }

    private void clearCartWithConfirmation() {
        if (saleOutcomeUncertain || saleInFlight) {
            showStatus("Verify the previous sale in Sales history before clearing this cart.", true);
            return;
        }
        if (cartItems.isEmpty()) {
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Clear cart");
        confirmation.setHeaderText("Remove all products from this cart?");
        confirmation.setContentText("The invoice number will remain unchanged.");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK) {
            billingService.clearCart();
            updateCart();
            setStatus("Cart cleared.", false);
        }
    }

    private void showSalesHistory() {
        if (backendApi == null) {
            showStatus("Sales history requires a signed-in SmartStock session.", true);
            return;
        }
        backendApi.listSales(0, 50).whenComplete((page, error) -> javafx.application.Platform.runLater(() -> {
            if (error != null) { showStatus(apiMessage(error), true); return; }
            presentSalesHistory(page);
        }));
        setStatus("Loading authenticated sales history…", false);
    }

    private void presentSalesHistory(SalesPage page) {
        List<SaleInfo> sales = page == null || page.content() == null ? List.of() : page.content();
        ComboBox<SaleInfo> selector = new ComboBox<>(FXCollections.observableArrayList(sales));
        selector.setMaxWidth(Double.MAX_VALUE);
        selector.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(SaleInfo sale, boolean empty) {
                super.updateItem(sale, empty);
                setText(empty || sale == null ? null : saleSummary(sale));
            }
        });
        selector.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override protected void updateItem(SaleInfo sale, boolean empty) {
                super.updateItem(sale, empty);
                setText(empty || sale == null ? "Select a persisted sale" : saleSummary(sale));
            }
        });
        if (!sales.isEmpty()) selector.getSelectionModel().selectFirst();
        Label instruction = new Label(saleOutcomeUncertain
                ? "Compare the sale time, amount, and items with the pending cart before selecting it. If no matching sale appears, confirm after reviewing this history page."
                : "Recent persisted sales (page " + (page.number() + 1) + " of " + Math.max(1, page.totalPages()) + ").");
        instruction.setWrapText(true);
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Sales history");
        dialog.setHeaderText(saleOutcomeUncertain ? "Verify the uncertain sale" : "Recent sales");
        dialog.getDialogPane().setContent(new VBox(10, instruction, selector,
                new Label("Showing " + sales.size() + " of " + page.totalElements() + " sales. Use page controls in follow-up if more history is needed.")));
        ButtonType selectSale = new ButtonType("Confirm selected sale", ButtonBar.ButtonData.OK_DONE);
        ButtonType noSale = new ButtonType("No matching sale; allow retry", ButtonBar.ButtonData.OTHER);
        ButtonType returnsButton = new ButtonType("Returns & refunds", ButtonBar.ButtonData.OTHER);
        ButtonType previousPage = new ButtonType("Previous page", ButtonBar.ButtonData.LEFT);
        ButtonType nextPage = new ButtonType("Next page", ButtonBar.ButtonData.RIGHT);
        dialog.getDialogPane().getButtonTypes().addAll(selectSale,
                saleOutcomeUncertain && page.number() + 1 >= page.totalPages() ? noSale : ButtonType.CLOSE);
        dialog.getDialogPane().getButtonTypes().add(returnsButton);
        if (page.number() > 0) dialog.getDialogPane().getButtonTypes().add(previousPage);
        if (page.number() + 1 < page.totalPages()) dialog.getDialogPane().getButtonTypes().add(nextPage);
        dialog.showAndWait().ifPresent(result -> {
            if (result == nextPage || result == previousPage) {
                int targetPage = page.number() + (result == nextPage ? 1 : -1);
                backendApi.listSales(targetPage, page.size()).whenComplete((loaded, error) ->
                        javafx.application.Platform.runLater(() -> {
                            if (error != null) showStatus(apiMessage(error), true);
                            else presentSalesHistory(loaded);
                        }));
            } else if (result == returnsButton) {
                SaleInfo sale=selector.getValue();
                if(sale==null){showStatus("Select a saved sale to manage its returns.",true);return;}
                showReturnDialog(sale);
            } else if (result == selectSale) {
                SaleInfo sale = selector.getValue();
                if (sale == null) { showStatus("Select a sale to confirm.", true); return; }
                if (saleOutcomeUncertain && !matchesPendingSale(sale)) {
                    showStatus("That history record does not match the pending cart, discount, and tax. The cart remains locked.", true);
                    return;
                }
                try {
                    boolean resolvingUncertain = saleOutcomeUncertain;
                    PaymentMethod method = PaymentMethod.valueOf(sale.paymentMethod().trim().toUpperCase(Locale.ROOT));
                    BigDecimal received = resolvingUncertain ? pendingReceived : null;
                    if (resolvingUncertain && pendingRequest != null
                            && method != PaymentMethod.valueOf(pendingRequest.paymentMethod())) {
                        showStatus("Persisted payment method does not match the pending sale.", true);
                        return;
                    }
                    completedInvoice = invoiceFromSale(sale, received, method);
                    showPersistedInvoiceIdentity();
                    saleOutcomeUncertain = false;
                    pendingRequest = null;
                    billingService.clearCart();
                    previewButton.setDisable(false);
                    printButton.setDisable(false);
                    updateCart();
                    loadProducts();
                    showStatus("Persisted sale #" + sale.id() + " confirmed from Sales history.", false);
                    showInvoicePreview(completedInvoice);
                } catch (RuntimeException invalid) {
                    showStatus("Selected history record could not be validated as this sale.", true);
                }
            } else if (result == noSale && saleOutcomeUncertain) {
                saleOutcomeUncertain = false;
                pendingRequest = null;
                updateCart();
                showStatus("History reviewed; no matching sale selected. The cart is available for a new attempt.", false);
            }
        });
    }

    private void showReturnDialog(SaleInfo sale) {
        if(backendApi==null){showStatus("Returns require an authenticated SmartStock session.",true);return;}
        ComboBox<SaleInfo.Item> saleLine=new ComboBox<>(FXCollections.observableArrayList(sale.items().stream()
                .filter(item->item.saleItemId()!=null&&item.saleItemId()>0).toList()));
        saleLine.setMaxWidth(Double.MAX_VALUE);
        saleLine.setCellFactory(list->new javafx.scene.control.ListCell<>(){@Override protected void updateItem(SaleInfo.Item item,boolean empty){super.updateItem(item,empty);setText(empty||item==null?null:item.productName()+" · sold "+item.quantity()+" "+item.unit());}});
        saleLine.setButtonCell(new javafx.scene.control.ListCell<>(){@Override protected void updateItem(SaleInfo.Item item,boolean empty){super.updateItem(item,empty);setText(empty||item==null?"Choose a sale line":item.productName()+" · "+item.quantity()+" "+item.unit());}});
        if(!saleLine.getItems().isEmpty())saleLine.getSelectionModel().selectFirst();
        TextField quantity=new TextField("1"); quantity.setPromptText("Return quantity");
        TextField reason=new TextField(); reason.setPromptText("Return reason");
        TextField restock=new TextField("1"); restock.setPromptText("Restock quantity; use 0 for quarantine");
        ComboBox<String> quarantineReason=new ComboBox<>(FXCollections.observableArrayList("DAMAGED","EXPIRED","NON_SALEABLE"));quarantineReason.getSelectionModel().selectFirst();
        ComboBox<String> refundMethod=new ComboBox<>(FXCollections.observableArrayList("CASH","UPI","CARD","OTHER"));refundMethod.getSelectionModel().selectFirst();
        TextField reference=new TextField();reference.setPromptText("Refund payment reference (optional)");
        ListView<SaleReturnInfo> history=new ListView<>();history.setPrefHeight(130);
        history.setCellFactory(list->new ListCell<>(){@Override protected void updateItem(SaleReturnInfo item,boolean empty){super.updateItem(item,empty);setText(empty||item==null?null:"Return #"+item.id()+" · "+item.status()+" · "+item.reason()+(item.items()==null?"":item.items().stream().flatMap(line->line.allocations()==null?java.util.stream.Stream.empty():line.allocations().stream()).map(a->" · "+a.quantity()+" "+a.disposition()+" "+(a.unitCost()==null?"unknown cost":"cost "+formatCurrency(a.unitCost()))).reduce("",String::concat))+(item.refund()==null?"":" · refund "+formatCurrency(item.refund().amount())+" "+item.refund().status()));}});
        Label status=new Label("Loading return history…");status.setWrapText(true);
        Button request=new Button("Request return");Button approve=new Button("Approve selected");Button reject=new Button("Reject selected");Button settle=new Button("Settle selected refund");Button fail=new Button("Record refund failure");
        VBox content=new VBox(8,new Label("Sale #"+sale.id()+" — original bill totals and source allocations remain unchanged."),saleLine,quantity,reason,
                new HBox(8,new Label("Restock eligible quantity"),restock),new HBox(8,new Label("Quarantine reason"),quarantineReason),refundMethod,reference,new HBox(8,request,approve,reject,settle,fail),status,history);
        Dialog<Void> dialog=new Dialog<>();dialog.setTitle("Returns and refunds · Sale #"+sale.id());dialog.getDialogPane().setContent(content);dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);dialog.getDialogPane().setPrefWidth(650);
        Runnable refresh=()->backendApi.listSaleReturns(sale.id()).whenComplete((rows,error)->Platform.runLater(()->{if(error!=null){status.setText("Could not load return history. "+apiMessage(error));return;}history.getItems().setAll(rows);status.setText(rows.isEmpty()?"No return requests are recorded for this sale.":"Requests reserve sold quantities. Approval restores only eligible original batches; unknown or expired lots remain quarantined.");}));
        request.setOnAction(event->{SaleInfo.Item selected=saleLine.getValue();try{if(selected==null||reason.getText().isBlank())throw new IllegalArgumentException();BigDecimal qty=new BigDecimal(quantity.getText());if(qty.signum()<=0||qty.compareTo(selected.quantity())>0)throw new IllegalArgumentException();status.setText("Submitting return request…");backendApi.requestSaleReturn(sale.id(),new com.smartstock.desktop.api.SaleReturnRequest(reason.getText().trim(),List.of(new com.smartstock.desktop.api.SaleReturnRequest.Item(selected.saleItemId(),qty))),java.util.UUID.randomUUID().toString()).whenComplete((saved,error)->Platform.runLater(()->{status.setText(error==null?"Return #"+saved.id()+" recorded and awaiting review.":apiMessage(error));refresh.run();}));}catch(RuntimeException invalid){status.setText("Choose a sale line, enter a positive quantity no greater than sold, and provide a reason.");}});
        approve.setOnAction(event->{SaleReturnInfo selected=history.getSelectionModel().getSelectedItem();if(selected==null||!"PENDING".equals(selected.status())){status.setText("Choose a pending return request.");return;}try{if(selected.items().size()!=1)throw new IllegalArgumentException();SaleReturnInfo.Item line=selected.items().getFirst();BigDecimal restockQty=new BigDecimal(restock.getText());if(restockQty.signum()<0||restockQty.compareTo(line.requestedQuantity())>0)throw new IllegalArgumentException();var body=new com.smartstock.desktop.api.SaleReturnApproval(refundMethod.getValue(),List.of(new com.smartstock.desktop.api.SaleReturnApproval.Item(line.saleItemId(),line.requestedQuantity(),restockQty,quarantineReason.getValue())));status.setText("Approving return…");backendApi.approveSaleReturn(selected.id(),body,java.util.UUID.randomUUID().toString()).whenComplete((saved,error)->Platform.runLater(()->{status.setText(error==null?"Return approved; refund "+formatCurrency(saved.refund().amount())+" is pending settlement.":apiMessage(error));refresh.run();}));}catch(RuntimeException invalid){status.setText("This action supports one item per request; enter a valid restock quantity (0 quarantines all returned items).");}});
        reject.setOnAction(event->{SaleReturnInfo selected=history.getSelectionModel().getSelectedItem();if(selected==null||!"PENDING".equals(selected.status())){status.setText("Choose a pending return request.");return;}backendApi.rejectSaleReturn(selected.id(),"Owner rejected after inspection").whenComplete((saved,error)->Platform.runLater(()->{status.setText(error==null?"Return rejected; no stock or refund was posted.":apiMessage(error));refresh.run();}));});
        settle.setOnAction(event->{SaleReturnInfo selected=history.getSelectionModel().getSelectedItem();if(selected==null||selected.refund()==null||!"PENDING".equals(selected.refund().status())){status.setText("Choose a return with a pending refund.");return;}backendApi.settleSaleRefund(selected.refund().id(),reference.getText().trim(),java.util.UUID.randomUUID().toString()).whenComplete((saved,error)->Platform.runLater(()->{status.setText(error==null?"Refund #"+saved.id()+" marked settled.":apiMessage(error));refresh.run();}));});
        fail.setOnAction(event->{
            SaleReturnInfo selected=history.getSelectionModel().getSelectedItem();
            if(selected==null||selected.refund()==null||!"PENDING".equals(selected.refund().status())){status.setText("Choose a return with a pending refund.");return;}
            TextInputDialog why=new TextInputDialog();why.setTitle("Record refund failure");why.setHeaderText("Keep the refund transaction auditable");why.setContentText("Reason:");
            why.showAndWait().filter(value->!value.isBlank()).ifPresent(value->backendApi.failSaleRefund(selected.refund().id(),value.trim())
                    .whenComplete((saved,error)->Platform.runLater(()->{status.setText(error==null?"Refund #"+saved.id()+" marked failed.":apiMessage(error));refresh.run();})));
        });
        refresh.run();dialog.showAndWait();
    }

    private static String saleSummary(SaleInfo sale) {
        String lines = sale.items() == null ? "" : sale.items().stream()
                .map(item -> item.productName() + " × " + item.quantity().stripTrailingZeros().toPlainString()
                        + " @ " + item.unitPrice())
                .collect(java.util.stream.Collectors.joining(", "));
        return "Sale #" + sale.id() + " • " + sale.soldAt() + " • " + sale.totalAmount()
                + " • " + sale.paymentMethod() + " • " + lines;
    }

    private boolean matchesPendingSale(SaleInfo sale) {
        return SaleResponseValidator.matches(pendingRequest, sale);
    }

    private void showPersistedInvoiceIdentity() {
        invoiceNumber = completedInvoice.invoiceNumber();
        invoiceCreatedAt = completedInvoice.createdAt();
        invoiceNumberLabel.setText(invoiceNumber);
        invoiceDateLabel.setText(invoiceCreatedAt.format(INVOICE_DATE_FORMAT));
    }

    private void showInvoicePreview(Invoice invoice) {
        Stage previewStage = createInvoicePreviewStage(invoice);
        previewStage.show();
        previewStage.centerOnScreen();
        if (completedInvoice != null) {
            previewButton.setDisable(false);
            printButton.setDisable(false);
        }
    }

    Stage createInvoicePreviewStage(Invoice invoice) {
        Stage previewStage = new Stage();
        previewStage.setTitle("Invoice preview - " + invoice.invoiceNumber());
        Window owner = getScene() == null ? null : getScene().getWindow();
        if (owner != null) {
            previewStage.initOwner(owner);
        }
        ScrollPane preview = new ScrollPane(createInvoiceLayout(invoice));
        preview.setFitToWidth(true);
        preview.setPrefViewportWidth(810);
        preview.setPrefViewportHeight(610);
        preview.getStyleClass().add("billing-preview-scroll");
        Button printAction = new Button("Print Invoice");
        printAction.getStyleClass().add("billing-primary-button");
        printAction.setOnAction(event -> printInvoice(invoice));
        Button closeAction = new Button("Close");
        closeAction.setOnAction(event -> previewStage.close());
        HBox actions = new HBox(8, closeAction, printAction);
        actions.setAlignment(Pos.CENTER_RIGHT);
        actions.setPadding(new Insets(12, 18, 12, 18));
        VBox content = new VBox(preview, actions);
        VBox.setVgrow(preview, Priority.ALWAYS);
        Scene previewScene = new Scene(content, INVOICE_PREVIEW_WIDTH, INVOICE_PREVIEW_HEIGHT);
        if (getScene() != null) {
            previewScene.getStylesheets().addAll(getScene().getStylesheets());
        }
        previewStage.setScene(previewScene);
        previewStage.setWidth(INVOICE_PREVIEW_WIDTH);
        previewStage.setHeight(INVOICE_PREVIEW_HEIGHT);
        previewStage.setResizable(true);
        return previewStage;
    }

    private VBox createInvoiceLayout(Invoice invoice) {
        return createInvoiceLayout(invoice, 0, invoice.items().size(), true);
    }

    private VBox createInvoiceLayout(Invoice invoice, int from, int to, boolean includeTotals) {
        VBox invoicePage = new VBox(13);
        invoicePage.getStyleClass().add("billing-invoice-paper");
        invoicePage.setPadding(new Insets(30));
        invoicePage.setPrefWidth(pageWidth);

        var profile = backendApi == null ? null : backendApi.currentProfile().orElse(null);
        Label shopName = new Label(profile == null ? "SmartStock Grocery" : profile.shopName());
        shopName.getStyleClass().add("billing-invoice-shop-name");
        Label address = new Label(profile == null ? "12 Market Road, Bengaluru, Karnataka 560001"
                : profile.shopLocation() == null ? "" : profile.shopLocation());
        address.getStyleClass().add("billing-invoice-muted");
        Label contact = new Label(profile == null ? "Sample shop details - prototype invoice" : profile.ownerEmail());
        contact.getStyleClass().add("billing-invoice-muted");
        VBox shopDetails = new VBox(4, shopName, address, contact);

        Label invoiceHeading = new Label("INVOICE");
        invoiceHeading.getStyleClass().add("billing-invoice-heading");
        Label invoiceNumber = new Label("Invoice: " + invoice.invoiceNumber());
        Label invoiceDate = new Label("Date: " + invoice.createdAt().format(INVOICE_DATE_FORMAT));
        VBox invoiceMetadata = new VBox(4, invoiceNumber, invoiceDate);

        VBox lines = new VBox(0);
        double columnBaseWidth = (pageWidth - 60) / 6.6;
        HBox columns = new HBox();
        columns.getStyleClass().add("billing-invoice-columns");
        columns.getChildren().addAll(
                invoiceColumn("ITEM", 2.6, columnBaseWidth),
                invoiceColumn("QTY", 0.7, columnBaseWidth),
                invoiceColumn("RATE", 1.1, columnBaseWidth),
                invoiceColumn("DISCOUNT", 1.0, columnBaseWidth),
                invoiceColumn("AMOUNT", 1.2, columnBaseWidth));
        lines.getChildren().add(columns);
        for (InvoiceItem item : invoice.items().subList(from, to)) {
            HBox row = new HBox();
            row.getStyleClass().add("billing-invoice-line");
            row.getChildren().addAll(
                    invoiceColumn(item.product().name() + "\n" + item.product().sku(), 2.6, columnBaseWidth),
                    invoiceColumn(item.quantity().stripTrailingZeros().toPlainString() + " " + item.product().unit(),
                            0.7, columnBaseWidth),
                    invoiceColumn(formatCurrency(item.unitPrice()), 1.1, columnBaseWidth),
                    invoiceColumn(formatCurrency(item.totalDiscount()), 1.0, columnBaseWidth),
                    invoiceColumn(formatCurrency(item.taxableAmount()), 1.2, columnBaseWidth));
            lines.getChildren().add(row);
        }

        if (!includeTotals) {
            invoicePage.getChildren().addAll(shopDetails, separator(), invoiceHeading, invoiceMetadata, separator(), lines,
                    new Label("Continued on next page"));
            return invoicePage;
        }

        VBox totals = new VBox(7);
        totals.getStyleClass().add("billing-invoice-totals");
        if (includeTotals) {
        totals.getChildren().addAll(
                invoiceSummaryRow("Subtotal", invoice.subtotal()),
                invoiceSummaryRow("Total discount", invoice.discount()),
                invoiceSummaryRow("Taxable amount", invoice.taxableAmount()));
        TreeMap<BigDecimal, BigDecimal> invoiceTax = new TreeMap<>();
        invoice.items().forEach(item -> invoiceTax.merge(item.taxRatePercent(), item.taxAmount(), BigDecimal::add));
        invoiceTax.forEach((rate, amount) ->
                totals.getChildren().add(invoiceSummaryRow(
                        "Tax (" + rate.stripTrailingZeros().toPlainString() + "%)", amount)));
        totals.getChildren().add(invoiceSummaryRow("Tax total", invoice.tax()));
        if (invoice.roundingAdjustment().signum() != 0) {
            totals.getChildren().add(invoiceSummaryRow("Rounding adjustment", invoice.roundingAdjustment()));
        }
        HBox grandTotal = invoiceSummaryRow("Grand total", invoice.grandTotal());
        grandTotal.getStyleClass().add("billing-invoice-grand-total");
        totals.getChildren().add(grandTotal);
        totals.getChildren().add(invoiceSummaryRow("Payment method", invoice.paymentMethod().toString()));
        if (invoice.paymentMethod() == PaymentMethod.CASH && invoice.amountReceived() != null) {
            totals.getChildren().add(invoiceSummaryRow("Amount received", invoice.amountReceived()));
            totals.getChildren().add(invoiceSummaryRow("Change due", invoice.changeDue()));
        }
        }

        Label thankYou = new Label("Thank you for shopping with us!");
        thankYou.getStyleClass().add("billing-invoice-thanks");
        invoicePage.getChildren().addAll(shopDetails, separator(), invoiceHeading, invoiceMetadata,
                separator(), lines);
        if (includeTotals) {
            invoicePage.getChildren().addAll(totals, thankYou);
        }
        return invoicePage;
    }

    private Label invoiceColumn(String text, double widthWeight, double baseWidth) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        label.setPrefWidth(baseWidth * widthWeight);
        label.getStyleClass().add("billing-invoice-cell");
        return label;
    }

    private HBox invoiceSummaryRow(String title, BigDecimal value) {
        return invoiceSummaryRow(title, formatCurrency(value));
    }

    private HBox invoiceSummaryRow(String title, String value) {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);
        Label name = new Label(title);
        Label amount = new Label(value);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        row.getChildren().addAll(name, spacer, amount);
        return row;
    }

    private Region separator() {
        Region line = new Region();
        line.getStyleClass().add("billing-invoice-separator");
        line.setMinHeight(1);
        return line;
    }

    private void printInvoice(Invoice invoice) {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            showAlert(Alert.AlertType.INFORMATION, "Printer unavailable",
                    "No printer is available. Connect a printer or select a system PDF printer and try again.");
            return;
        }
        Window owner = getScene() == null ? null : getScene().getWindow();
        if (owner == null || !job.showPrintDialog(owner)) {
            return;
        }
        job.getJobSettings().setPageLayout(job.getPrinter().createPageLayout(
                javafx.print.Paper.A4, javafx.print.PageOrientation.PORTRAIT, javafx.print.Printer.MarginType.DEFAULT));
        boolean printed = true;
        final int rowsPerPage = 14;
        for (int start = 0; start < invoice.items().size(); start += rowsPerPage) {
            int end = Math.min(start + rowsPerPage, invoice.items().size());
            printed = job.printPage(createInvoiceLayout(invoice, start, end, end == invoice.items().size()));
            if (!printed) break;
        }
        if (printed) {
            if (!job.endJob()) {
                showAlert(Alert.AlertType.ERROR, "Print failed", "The printer could not finish this invoice.");
            }
        } else {
            job.cancelJob();
            showAlert(Alert.AlertType.ERROR, "Print failed", "The invoice could not be sent to the printer.");
        }
    }

    List<VBox> createInvoicePrintPages(Invoice invoice) {
        List<VBox> pages = new java.util.ArrayList<>();
        List<InvoiceItem> items = invoice.items();
        if (items.isEmpty()) {
            pages.add(createInvoiceLayout(invoice, 0, 0, true));
            return pages;
        }
        for (int start = 0; start < items.size(); start += PRINT_LINES_PER_PAGE) {
            int end = Math.min(start + PRINT_LINES_PER_PAGE, items.size());
            pages.add(createInvoiceLayout(invoice, start, end, end == items.size()));
        }
        return pages;
    }

    private void showAlert(Alert.AlertType type, String title, String message) {
        Alert alert = new Alert(type);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    private void setStatus(String message, boolean error) {
        statusMessage.setText(message);
        statusMessage.getStyleClass().removeAll("billing-status-error", "billing-status-success");
        statusMessage.getStyleClass().add(error ? "billing-status-error" : "billing-status-success");
    }

    private void showStatus(String message, boolean error) {
        setStatus(message, error);
    }

    private static String formatCurrency(BigDecimal amount) {
        return CURRENCY.format(amount);
    }
}
