package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.CreateSaleRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleItemResponse;
import com.smartstock.desktop.api.SaleResponse;
import com.smartstock.desktop.api.SalesPageResponse;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import com.smartstock.desktop.billing.service.BillingService;
import com.smartstock.desktop.billing.service.BillingSaleService;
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
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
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
    private final ShopProfile shopProfile;
    private final BillingService billingService = new BillingService();
    private final BillingSaleService billingSaleService;
    private final List<Product> products = new ArrayList<>();
    private final ObservableList<CartItem> cartItems = FXCollections.observableArrayList();
    private final TextField searchField = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final TilePane productGrid = new TilePane();
    private final Label productCountLabel = new Label("0 products");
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
    private final ListView<SaleResponse> salesHistoryList = new ListView<>();
    private final VBox selectedSaleDetails = new VBox(4);
    private final Label historyStatusLabel = new Label("Sales history has not been loaded.");
    private final Button newerSalesButton = new Button("Newer");
    private final Button olderSalesButton = new Button("Older");
    private final Label historyPageLabel = new Label();
    private String invoiceNumber;
    private LocalDateTime invoiceCreatedAt;
    private Invoice completedInvoice;
    private BillingTotals currentTotals;
    private boolean productsLoading;
    private final AtomicBoolean submittingSale = new AtomicBoolean();
    private boolean saleOutcomeRequiresVerification;
    private boolean salesHistoryReviewed;
    private boolean salesHistoryLoading;
    private int historyPageIndex;
    private int historyTotalPages;
    private final Set<Integer> viewedHistoryPages = new HashSet<>();

    public BillingView(BackendApi backendApi, ShopProfile shopProfile) {
        this.backendApi = java.util.Objects.requireNonNull(backendApi);
        this.shopProfile = shopProfile;
        this.billingSaleService = new BillingSaleService(backendApi);
        cartTable.setId("billing-cart-table");
        searchField.setId("billing-product-search");
        categoryFilter.setId("billing-category-filter");
        billDiscountField.setId("billing-discount-input");
        taxRateField.setId("billing-tax-rate-input");
        paymentMethod.setId("billing-payment-method");
        amountReceivedField.setId("billing-amount-received");
        completeSaleButton.setId("billing-complete-sale");
        clearCartButton.setId("billing-clear-cart");
        newBillButton.setId("billing-new-bill");
        getStyleClass().add("billing-view");
        setSpacing(16);
        setPadding(new Insets(28, 30, 34, 30));
        setMinWidth(0);

        getChildren().addAll(createHeader(), createInvoiceBar(), statusMessage,
                createRecoveryPanel(), createWorkspace());
        VBox.setVgrow(getChildren().get(getChildren().size() - 1), Priority.ALWAYS);

        startNewInvoice();
        configureProducts();
        configureCart();
        configureCheckout();
        updateCart();
        loadProducts();
    }

    private VBox createRecoveryPanel() {
        recoveryPanel.getStyleClass().add("billing-panel");
        recoveryPanel.setId("billing-uncertain-recovery-panel");
        recoveryPanel.setVisible(false);
        recoveryPanel.setManaged(false);
        Label warning = new Label("The last sale may have been saved. Review Sales History before starting another bill.");
        warning.getStyleClass().add("billing-status-error");
        warning.setWrapText(true);
        checkHistoryButton.setId("billing-check-sales-history");
        checkHistoryButton.getStyleClass().add("billing-secondary-button");
        checkHistoryButton.setOnAction(event -> loadSalesHistory());
        salesHistoryList.setId("billing-sales-history-list");
        salesHistoryList.setPrefHeight(190);
        salesHistoryList.setPlaceholder(new Label("Load Sales History to review recent saved sales."));
        salesHistoryList.setCellFactory(list -> new ListCell<>() {
            @Override
            protected void updateItem(SaleResponse sale, boolean empty) {
                super.updateItem(sale, empty);
                if (empty || sale == null) {
                    setText(null);
                } else {
                    String date = sale.soldAt() == null ? "Date unavailable"
                            : sale.soldAt().atZone(java.time.ZoneId.systemDefault()).format(INVOICE_DATE_FORMAT);
                    setText("Sale " + displayValue(sale.id()) + "  ·  " + date + "  ·  "
                            + displayAmount(sale.totalAmount())
                            + "  ·  " + displayValue(sale.paymentMethod()));
                }
            }
        });
        selectedSaleDetails.setId("billing-selected-sale-details");
        selectedSaleDetails.getStyleClass().add("billing-summary");
        selectedSaleDetails.getChildren().setAll(new Label("Select a sale to review its saved details."));
        salesHistoryList.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> renderSelectedSaleDetails(selected));
        historyStatusLabel.setId("billing-history-status");
        newerSalesButton.setId("billing-history-newer");
        newerSalesButton.setOnAction(event -> loadSalesHistory(historyPageIndex - 1));
        olderSalesButton.setId("billing-history-older");
        olderSalesButton.setOnAction(event -> loadSalesHistory(historyPageIndex + 1));
        historyPageLabel.setId("billing-history-page-label");
        HBox historyNavigation = new HBox(8, newerSalesButton, historyPageLabel, olderSalesButton);
        historyNavigation.setAlignment(Pos.CENTER_LEFT);
        acknowledgeHistoryButton.setId("billing-acknowledge-history");
        acknowledgeHistoryButton.getStyleClass().add("billing-complete-button");
        acknowledgeHistoryButton.setDisable(true);
        acknowledgeHistoryButton.setOnAction(event -> acknowledgeHistoryAndStartNewBill());
        recoveryPanel.getChildren().setAll(warning, checkHistoryButton, historyStatusLabel,
                salesHistoryList, selectedSaleDetails, historyNavigation, acknowledgeHistoryButton);
        renderHistoryPageNavigation();
        return recoveryPanel;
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
        invoiceDateLabel.getStyleClass().add("billing-meta-value");
        invoiceDetails.getChildren().addAll(invoiceCaption, invoiceNumberLabel, invoiceDateLabel);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        newBillButton.getStyleClass().add("billing-secondary-button");
        newBillButton.setOnAction(event -> startNewInvoiceWithConfirmation());
        clearCartButton.getStyleClass().add("billing-danger-button");
        clearCartButton.setOnAction(event -> clearCartWithConfirmation());
        previewButton.getStyleClass().add("billing-secondary-button");
        previewButton.setDisable(true);
        previewButton.setOnAction(event -> {
            if (completedInvoice != null) {
                showInvoicePreview(completedInvoice);
            }
        });
        printButton.getStyleClass().add("billing-secondary-button");
        printButton.setDisable(true);
        printButton.setOnAction(event -> {
            if (completedInvoice != null) {
                printInvoice(completedInvoice);
            }
        });
        bar.getChildren().addAll(invoiceDetails, spacer, previewButton, printButton, newBillButton, clearCartButton);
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
        productCountLabel.getStyleClass().add("billing-muted");
        Button refreshProductsButton = new Button("Refresh");
        refreshProductsButton.getStyleClass().add("billing-secondary-button");
        refreshProductsButton.setOnAction(event -> loadProducts());
        heading.getChildren().addAll(title, spacer, productCountLabel, refreshProductsButton);

        searchField.setPromptText("Search by product name or SKU");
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
        addButton.setMaxWidth(Double.MAX_VALUE);
        addButton.setDisable(product.availableStock().signum() == 0 || completedInvoice != null
                || submittingSale.get() || saleOutcomeRequiresVerification);
        addButton.setOnAction(event -> addProduct(product));
        VBox.setVgrow(addButton, Priority.ALWAYS);
        card.getChildren().addAll(category, name, sku, priceRow, addButton);
        return card;
    }

    private void loadProducts() {
        productsLoading = true;
        productCountLabel.setText("Loading products…");
        renderProducts();
        backendApi.listProducts(null).whenComplete((results, error) -> Platform.runLater(() -> {
            productsLoading = false;
            if (error != null) {
                productCountLabel.setText("Products unavailable");
                productGrid.getChildren().setAll(new Label("Could not load products. " + describeError(error)));
                setStatus("Product loading failed. Check your connection and refresh.", true);
                return;
            }
            products.clear();
            results.stream().filter(ProductInfo::active).forEach(info -> {
                try {
                    products.add(toBillingProduct(info));
                } catch (RuntimeException ignored) {
                    // Invalid catalog rows are excluded from billing rather than assigned invented values.
                }
            });
            categoryFilter.getItems().setAll("All categories");
            productCountLabel.setText(products.size() + (products.size() == 1 ? " product" : " products"));
            products.stream().map(Product::category).distinct().sorted().forEach(categoryFilter.getItems()::add);
            categoryFilter.getSelectionModel().selectFirst();
            renderProducts();
            setStatus(products.isEmpty() ? "No active products are available to bill." : "Products loaded.", false);
        }));
    }

    private static Product toBillingProduct(ProductInfo info) {
        return new Product(info.id(), info.name(),
                info.category() == null || info.category().isBlank() ? "Uncategorized" : info.category(),
                info.sku() == null || info.sku().isBlank() ? "ID " + info.id() : info.sku(),
                info.unit(), info.sellingPrice() == null ? ZERO : info.sellingPrice(),
                info.currentStock() == null ? ZERO : info.currentStock(), ZERO, ZERO);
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
        billDiscountField.setPrefWidth(82);
        billDiscountField.setAlignment(Pos.CENTER_RIGHT);
        billDiscountField.textProperty().addListener((observable, previous, value) -> updateCart());
        discountRow.getChildren().addAll(discountLabel, spacer, billDiscountField);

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
        amountReceivedField.setPrefWidth(112);
        amountReceivedField.setAlignment(Pos.CENTER_RIGHT);
        amountReceivedField.textProperty().addListener((observable, previous, value) -> updateChange());
        receivedRow.getChildren().addAll(receivedLabel, receivedSpacer, amountReceivedField);
        HBox changeRow = summaryRow("Change due", changeValue);

        completeSaleButton.getStyleClass().add("billing-complete-button");
        completeSaleButton.setMaxWidth(Double.MAX_VALUE);
        completeSaleButton.setOnAction(event -> completeSale());
        Label prototypeNote = new Label("Prototype only - no payment is processed or saved.");
        prototypeNote.setText("Tax rate (%) must be entered explicitly for this sale.");
        prototypeNote.getStyleClass().add("billing-prototype-note");
        prototypeNote.setWrapText(true);

        HBox taxRow = new HBox(10);
        taxRow.setAlignment(Pos.CENTER_LEFT);
        Label taxLabel = new Label("Tax rate (%)");
        taxLabel.getStyleClass().add("billing-summary-label");
        Region taxSpacer = new Region();
        HBox.setHgrow(taxSpacer, Priority.ALWAYS);
        taxRateField.setPromptText("Required");
        taxRateField.getStyleClass().add("billing-input");
        taxRateField.setPrefWidth(82);
        taxRateField.setAlignment(Pos.CENTER_RIGHT);
        taxRateField.textProperty().addListener((observable, previous, value) -> updateCart());
        taxRow.getChildren().addAll(taxLabel, taxSpacer, taxRateField);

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

    private void addProduct(Product product) {
        if (completedInvoice != null) {
            return;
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
                readTaxRate();
                currentTotals = billingService.summarizeSale(discount, readTaxRate());
                subtotalValue.setText(formatCurrency(currentTotals.subtotal()));
                discountValue.setText(formatCurrency(currentTotals.discount()));
                taxableValue.setText(formatCurrency(currentTotals.taxableAmount()));
                taxValue.setText(formatCurrency(currentTotals.tax()));
                totalValue.setText(formatCurrency(currentTotals.grandTotal()));
                updateTaxBreakdown(currentTotals.taxByRate());
            } catch (IllegalArgumentException exception) {
                discountValid = false;
                currentTotals = null;
                subtotalValue.setText("—");
                discountValue.setText("—");
                taxableValue.setText("—");
                taxValue.setText("—");
                totalValue.setText("—");
                showStatus(exception.getMessage(), true);
                taxBreakdown.getChildren().setAll(new Label("Tax: —"));
            }
        completeSaleButton.setDisable(!discountValid || completedInvoice != null || submittingSale.get()
                || saleOutcomeRequiresVerification);
        }
        boolean active = completedInvoice == null && !submittingSale.get() && !saleOutcomeRequiresVerification;
        billDiscountField.setDisable(!active);
        taxRateField.setDisable(!active);
        cartTable.setDisable(!active);
        clearCartButton.setDisable(!active);
        newBillButton.setDisable(submittingSale.get() || saleOutcomeRequiresVerification);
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
            backendApi.listSales(pageIndex, 100, null, null).whenComplete((page, error) -> Platform.runLater(() -> {
                salesHistoryLoading = false;
                checkHistoryButton.setDisable(false);
                if (error != null) {
                    historyStatusLabel.setText("Could not load Sales History. " + describeError(error));
                    renderHistoryPageNavigation();
                    return;
                }
                if (page == null || page.content() == null || page.totalElements() < 0 || page.totalPages() < 0
                        || page.number() != pageIndex
                        || (page.totalElements() == 0 && (!page.content().isEmpty() || page.totalPages() != 0))
                        || (page.totalElements() > 0
                                && (page.totalPages() == 0 || page.content().isEmpty() || pageIndex >= page.totalPages()))
                        || page.size() <= 0 || page.numberOfElements() != page.content().size()
                        || page.content().size() > page.size() || page.empty() != page.content().isEmpty()
                        || (page.totalElements() > 0 && page.totalPages()
                                != (page.totalElements() + page.size() - 1) / page.size())
                        || page.content().stream().anyMatch(sale -> !isValidHistorySale(sale))) {
                    historyStatusLabel.setText("Sales History returned incomplete data. Retry the history check.");
                    acknowledgeHistoryButton.setDisable(true);
                    renderHistoryPageNavigation();
                    return;
                }
                List<SaleResponse> sales = page.content();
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
            historyStatusLabel.setText("Could not load Sales History. " + describeError(exception));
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

    private static boolean isValidHistorySale(SaleResponse sale) {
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
        for (SaleItemResponse item : sale.items()) {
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

    private void renderSelectedSaleDetails(SaleResponse sale) {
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

    private BigDecimal readTaxRate() {
        String text = taxRateField.getText() == null ? "" : taxRateField.getText().trim();
        if (text.isEmpty()) throw new IllegalArgumentException("Enter the tax rate for this sale (use 0 if no tax applies).");
        BigDecimal rate = new BigDecimal(text);
        if (rate.signum() < 0 || rate.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Tax rate must be between 0 and 100%.");
        }
        return rate;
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
        if (currentTotals == null) {
            changeValue.setText("—");
            return;
        }
        if (paymentMethod.getValue() != PaymentMethod.CASH) {
            amountReceivedField.setText(currentTotals.grandTotal().toPlainString());
            amountReceivedField.setDisable(completedInvoice != null || submittingSale.get()
                    || saleOutcomeRequiresVerification);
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
            BigDecimal change = received.subtract(currentTotals.grandTotal());
            changeValue.setText(change.signum() < 0
                    ? "Amount due " + formatCurrency(change.abs())
                    : formatCurrency(change));
        } catch (NumberFormatException exception) {
            changeValue.setText("Enter a valid amount");
        }
    }

    private void completeSale() {
        if (completedInvoice != null || currentTotals == null || !submittingSale.compareAndSet(false, true)) {
            return;
        }
        try {
            BigDecimal taxRate = readTaxRate();
            BigDecimal received = paymentMethod.getValue() == PaymentMethod.CASH
                    ? new BigDecimal(amountReceivedField.getText().trim())
                    : currentTotals.grandTotal();
            if (received.compareTo(currentTotals.grandTotal()) < 0) {
                throw new IllegalArgumentException("Amount received must cover the amount due.");
            }
            List<CartItem> submittedItems = List.copyOf(cartItems);
            PaymentMethod submittedPayment = paymentMethod.getValue();
            completeSaleButton.setDisable(true);
            setStatus("Submitting sale…", false);
            CreateSaleRequest request = billingSaleService.createRequest(
                    submittedItems, currentTotals, taxRate, submittedPayment);
            billingSaleService.submitSale(request, submittedItems, submittedPayment, received)
                    .whenComplete((invoice, error) -> Platform.runLater(() -> {
                submittingSale.set(false);
                if (error != null) {
                    Throwable cause = rootCause(error);
                    if (cause instanceof BillingSaleService.PersistedSaleResponseException) {
                        saleOutcomeRequiresVerification = true;
                        updateCart();
                        showStatus("The backend may have saved this sale but returned incomplete or inconsistent invoice data. "
                                + "Check sales history before retrying. No retry was sent.", true);
                        return;
                    }
                    if (cause instanceof BillingSaleService.LocalSaleValidationException) {
                        updateCart();
                        showStatus("Sale was not sent. " + describeError(error), true);
                        return;
                    }
                    if (requiresVerification(cause)) {
                        saleOutcomeRequiresVerification = true;
                        updateCart();
                        showStatus("The sale result is uncertain. Check sales history before submitting again. "
                                + "No retry was sent.", true);
                        return;
                    }
                    updateCart();
                    showStatus("The backend rejected the sale. " + describeError(error), true);
                    return;
                }
                completedInvoice = invoice;
                invoiceNumber = invoice.invoiceNumber();
                invoiceCreatedAt = invoice.createdAt();
                invoiceNumberLabel.setText(invoiceNumber);
                invoiceDateLabel.setText(invoiceCreatedAt.format(INVOICE_DATE_FORMAT));
                previewButton.setDisable(false);
                printButton.setDisable(false);
                setStatus("Sale " + invoiceNumber + " saved by the backend.", false);
                billingService.clearCart();
                updateCart();
                loadProducts();
                showInvoicePreview(completedInvoice);
            }));
        } catch (NumberFormatException exception) {
            submittingSale.set(false);
            showStatus("Enter a valid amount received.", true);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            submittingSale.set(false);
            showStatus(exception.getMessage(), true);
        }
    }

    private static String describeError(Throwable error) {
        Throwable cause = rootCause(error);
        return cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
    }

    private static boolean requiresVerification(Throwable error) {
        if (error instanceof com.smartstock.desktop.api.ApiException apiException) {
            int status = apiException.statusCode();
            return status == 408 || status >= 500 || "INVALID_BACKEND_RESPONSE".equals(apiException.code());
        }
        return true;
    }

    private static Throwable rootCause(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause instanceof java.util.concurrent.ExecutionException)
                && cause.getCause() != null) cause = cause.getCause();
        return cause;
    }

    private void startNewInvoiceWithConfirmation() {
        if (saleOutcomeRequiresVerification) return;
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
        if (cartItems.isEmpty() || saleOutcomeRequiresVerification) {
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
        HBox actions = new HBox(printAction);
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
        return createInvoiceLayout(invoice, invoice.items(), true, 560);
    }

    private VBox createInvoiceLayout(Invoice invoice, List<InvoiceItem> items, boolean includeTotals,
            double pageWidth) {
        VBox invoicePage = new VBox(13);
        invoicePage.getStyleClass().add("billing-invoice-paper");
        invoicePage.setPadding(new Insets(30));
        invoicePage.setPrefWidth(pageWidth);

        Label shopName = new Label(shopProfile == null ? "" : shopProfile.shopName());
        shopName.getStyleClass().add("billing-invoice-shop-name");
        Label address = new Label(shopProfile == null || shopProfile.shopLocation() == null
                ? "" : shopProfile.shopLocation());
        address.getStyleClass().add("billing-invoice-muted");
        VBox shopDetails = new VBox(4, shopName, address);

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
        for (InvoiceItem item : items) {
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

        VBox totals = new VBox(7);
        totals.getStyleClass().add("billing-invoice-totals");
        if (includeTotals) {
        totals.getChildren().addAll(
                invoiceSummaryRow("Subtotal", invoice.subtotal()),
                invoiceSummaryRow("Total discount", invoice.discount()),
                invoiceSummaryRow("Taxable amount", invoice.taxableAmount()));
        BigDecimal rate = invoice.items().isEmpty() ? ZERO : invoice.items().get(0).taxRatePercent();
        totals.getChildren().add(invoiceSummaryRow(
                "Tax (" + rate.stripTrailingZeros().toPlainString() + "%)", invoice.tax()));
        HBox grandTotal = invoiceSummaryRow("Grand total", invoice.grandTotal());
        grandTotal.getStyleClass().add("billing-invoice-grand-total");
        totals.getChildren().add(grandTotal);
        totals.getChildren().add(invoiceSummaryRow("Payment method", invoice.paymentMethod().toString()));
        if (invoice.paymentMethod() == PaymentMethod.CASH) {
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
                Paper.A4, PageOrientation.PORTRAIT, 36, 36, 36, 36));
        boolean printed = true;
        for (VBox page : createInvoicePrintPages(invoice)) {
            Scene printScene = new Scene(page, 523, 770);
            if (getScene() != null) {
                printScene.getStylesheets().addAll(getScene().getStylesheets());
            }
            page.applyCss();
            page.layout();
            if (!job.printPage(page)) {
                printed = false;
                break;
            }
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
            pages.add(createInvoiceLayout(invoice, List.of(), true, 523));
            return pages;
        }
        for (int start = 0; start < items.size(); start += PRINT_LINES_PER_PAGE) {
            int end = Math.min(start + PRINT_LINES_PER_PAGE, items.size());
            pages.add(createInvoiceLayout(invoice, items.subList(start, end), end == items.size(), 523));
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
