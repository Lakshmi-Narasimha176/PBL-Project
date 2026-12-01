package com.smartstock.desktop.ui;

import com.smartstock.desktop.billing.data.MockProductRepository;
import com.smartstock.desktop.billing.model.BillingTotals;
import com.smartstock.desktop.billing.model.CartItem;
import com.smartstock.desktop.billing.model.Invoice;
import com.smartstock.desktop.billing.model.InvoiceItem;
import com.smartstock.desktop.billing.model.PaymentMethod;
import com.smartstock.desktop.billing.model.Product;
import com.smartstock.desktop.billing.service.BillingService;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Orientation;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;

public final class BillingView extends VBox {
    private static final BigDecimal ZERO = BigDecimal.ZERO;
    private static final AtomicInteger INVOICE_SEQUENCE = new AtomicInteger();
    private static final DateTimeFormatter INVOICE_DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.ENGLISH);
    private static final DateTimeFormatter INVOICE_NUMBER_DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyMMdd");
    private static final NumberFormat CURRENCY = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));

    private final MockProductRepository productRepository = new MockProductRepository();
    private final BillingService billingService = new BillingService();
    private final List<Product> products = productRepository.findAll();
    private final ObservableList<CartItem> cartItems = FXCollections.observableArrayList();
    private final TextField searchField = new TextField();
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final TilePane productGrid = new TilePane();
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
    private final ComboBox<PaymentMethod> paymentMethod =
            new ComboBox<>(FXCollections.observableArrayList(PaymentMethod.values()));
    private final TextField amountReceivedField = new TextField("0.00");
    private final Button completeSaleButton = new Button("Complete sale");
    private final Button previewButton = new Button("Print preview");
    private final Button printButton = new Button("Print invoice");
    private final Button clearCartButton = new Button("Clear cart");
    private String invoiceNumber;
    private LocalDateTime invoiceCreatedAt;
    private Invoice completedInvoice;
    private BillingTotals currentTotals;

    public BillingView() {
        getStyleClass().add("billing-view");
        setSpacing(16);
        setPadding(new Insets(28, 30, 34, 30));
        setMinWidth(0);

        getChildren().addAll(createHeader(), createInvoiceBar(), statusMessage, createWorkspace());
        VBox.setVgrow(getChildren().get(getChildren().size() - 1), Priority.ALWAYS);

        startNewInvoice();
        configureProducts();
        configureCart();
        configureCheckout();
        updateCart();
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

        Button newBillButton = new Button("New bill");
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
        Label count = new Label(products.size() + " sample products");
        count.getStyleClass().add("billing-muted");
        heading.getChildren().addAll(title, spacer, count);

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
        products.stream()
                .map(Product::category)
                .distinct()
                .sorted()
                .forEach(categoryFilter.getItems()::add);
        categoryFilter.getSelectionModel().selectFirst();
        searchField.textProperty().addListener((observable, previous, value) -> renderProducts());
        categoryFilter.valueProperty().addListener((observable, previous, value) -> renderProducts());
        renderProducts();
    }

    private void renderProducts() {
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
            Label emptyState = new Label("No products match your search.");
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
        Label price = new Label(formatCurrency(product.sellingPrice()));
        price.getStyleClass().add("billing-product-price");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label stock = new Label("Stock " + product.availableStock().stripTrailingZeros().toPlainString());
        stock.getStyleClass().add(product.availableStock().compareTo(BigDecimal.valueOf(5)) <= 0
                ? "billing-stock-low"
                : "billing-stock-normal");
        priceRow.getChildren().addAll(price, spacer, stock);

        Button addButton = new Button(product.availableStock().signum() == 0 ? "Out of stock" : "+ Add to cart");
        addButton.getStyleClass().add("billing-add-button");
        addButton.setMaxWidth(Double.MAX_VALUE);
        addButton.setDisable(product.availableStock().signum() == 0 || completedInvoice != null);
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
        prototypeNote.getStyleClass().add("billing-prototype-note");
        prototypeNote.setWrapText(true);

        summary.getChildren().addAll(
                discountRow, paymentRow, receivedRow, changeRow, completeSaleButton, prototypeNote);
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
            billingService.addProduct(product);
            setStatus(product.name() + " added to the cart.", false);
            updateCart();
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
            taxBreakdown.getChildren().setAll(new Label("Tax by product rate: —"));
            completeSaleButton.setDisable(true);
        } else {
            try {
                BigDecimal discount = readBillDiscount();
                currentTotals = billingService.summarize(discount);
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
                showStatus("Enter a bill discount between 0 and 100.", true);
                taxBreakdown.getChildren().setAll(new Label("Tax by product rate: —"));
            }
            completeSaleButton.setDisable(!discountValid || completedInvoice != null);
        }
        boolean active = completedInvoice == null;
        billDiscountField.setDisable(!active);
        cartTable.setDisable(!active);
        clearCartButton.setDisable(!active);
        paymentMethod.setDisable(!active);
        amountReceivedField.setDisable(!active || paymentMethod.getValue() != PaymentMethod.CASH);
        cartTable.refresh();
        renderProducts();
        updateChange();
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
        if (currentTotals == null) {
            changeValue.setText("—");
            return;
        }
        if (paymentMethod.getValue() != PaymentMethod.CASH) {
            amountReceivedField.setText(currentTotals.grandTotal().toPlainString());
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
            BigDecimal change = received.subtract(currentTotals.grandTotal());
            changeValue.setText(change.signum() < 0
                    ? "Amount due " + formatCurrency(change.abs())
                    : formatCurrency(change));
        } catch (NumberFormatException exception) {
            changeValue.setText("Enter a valid amount");
        }
    }

    private void completeSale() {
        if (completedInvoice != null || currentTotals == null) {
            return;
        }
        try {
            BigDecimal received = paymentMethod.getValue() == PaymentMethod.CASH
                    ? new BigDecimal(amountReceivedField.getText().trim())
                    : currentTotals.grandTotal();
            completedInvoice = billingService.createInvoice(
                    invoiceNumber,
                    invoiceCreatedAt,
                    readBillDiscount(),
                    paymentMethod.getValue(),
                    received);
            setStatus("Sale completed in prototype mode. The invoice is ready to preview or print.", false);
            updateCart();
            showInvoicePreview(completedInvoice);
        } catch (NumberFormatException exception) {
            showStatus("Enter a valid amount received.", true);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            showStatus(exception.getMessage(), true);
        }
    }

    private void startNewInvoiceWithConfirmation() {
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
        invoiceNumber = "SS-" + invoiceCreatedAt.format(INVOICE_NUMBER_DATE_FORMAT)
                + "-" + String.format(Locale.ROOT, "%04d", INVOICE_SEQUENCE.incrementAndGet());
        invoiceNumberLabel.setText(invoiceNumber);
        invoiceDateLabel.setText(invoiceCreatedAt.format(INVOICE_DATE_FORMAT));
        billDiscountField.setText("0");
        amountReceivedField.setText("0.00");
        previewButton.setDisable(true);
        printButton.setDisable(true);
        clearCartButton.setDisable(false);
    }

    private void clearCartWithConfirmation() {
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

    private void showInvoicePreview(Invoice invoice) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Invoice preview - " + invoice.invoiceNumber());
        dialog.setHeaderText("Preview and print invoice");
        ButtonType printAction = new ButtonType("Print invoice", ButtonBar.ButtonData.OTHER);
        dialog.getDialogPane().getButtonTypes().setAll(printAction, ButtonType.CLOSE);
        ScrollPane preview = new ScrollPane(createInvoiceLayout(invoice));
        preview.setFitToWidth(true);
        preview.setPrefViewportWidth(560);
        preview.setPrefViewportHeight(590);
        preview.getStyleClass().add("billing-preview-scroll");
        dialog.getDialogPane().setContent(preview);
        dialog.setResultConverter(button -> button);
        ButtonType result = dialog.showAndWait().orElse(ButtonType.CANCEL);
        if (completedInvoice != null) {
            previewButton.setDisable(false);
            printButton.setDisable(false);
        }
        if (result == printAction) {
            printInvoice(invoice);
        }
    }

    private VBox createInvoiceLayout(Invoice invoice) {
        VBox invoicePage = new VBox(13);
        invoicePage.getStyleClass().add("billing-invoice-paper");
        invoicePage.setPadding(new Insets(30));
        invoicePage.setPrefWidth(560);

        Label shopName = new Label("SmartStock Grocery");
        shopName.getStyleClass().add("billing-invoice-shop-name");
        Label address = new Label("12 Market Road, Bengaluru, Karnataka 560001");
        address.getStyleClass().add("billing-invoice-muted");
        Label contact = new Label("Sample shop details - prototype invoice");
        contact.getStyleClass().add("billing-invoice-muted");
        VBox shopDetails = new VBox(4, shopName, address, contact);

        Label invoiceHeading = new Label("TAX INVOICE");
        invoiceHeading.getStyleClass().add("billing-invoice-heading");
        Label invoiceNumber = new Label("Invoice: " + invoice.invoiceNumber());
        Label invoiceDate = new Label("Date: " + invoice.createdAt().format(INVOICE_DATE_FORMAT));
        VBox invoiceMetadata = new VBox(4, invoiceNumber, invoiceDate);

        VBox lines = new VBox(0);
        HBox columns = new HBox();
        columns.getStyleClass().add("billing-invoice-columns");
        columns.getChildren().addAll(
                invoiceColumn("ITEM", 2.6),
                invoiceColumn("QTY", 0.7),
                invoiceColumn("RATE", 1.1),
                invoiceColumn("DISCOUNT", 1.0),
                invoiceColumn("AMOUNT", 1.2));
        lines.getChildren().add(columns);
        for (InvoiceItem item : invoice.items()) {
            HBox row = new HBox();
            row.getStyleClass().add("billing-invoice-line");
            row.getChildren().addAll(
                    invoiceColumn(item.product().name() + "\n" + item.product().sku(), 2.6),
                    invoiceColumn(item.quantity().stripTrailingZeros().toPlainString(), 0.7),
                    invoiceColumn(formatCurrency(item.unitPrice()), 1.1),
                    invoiceColumn(formatCurrency(item.totalDiscount()), 1.0),
                    invoiceColumn(formatCurrency(item.taxableAmount()), 1.2));
            lines.getChildren().add(row);
        }

        VBox totals = new VBox(7);
        totals.getStyleClass().add("billing-invoice-totals");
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
        HBox grandTotal = invoiceSummaryRow("Grand total", invoice.grandTotal());
        grandTotal.getStyleClass().add("billing-invoice-grand-total");
        totals.getChildren().add(grandTotal);
        totals.getChildren().add(invoiceSummaryRow("Payment method", invoice.paymentMethod().toString()));
        if (invoice.paymentMethod() == PaymentMethod.CASH) {
            totals.getChildren().add(invoiceSummaryRow("Amount received", invoice.amountReceived()));
            totals.getChildren().add(invoiceSummaryRow("Change due", invoice.changeDue()));
        }

        Label thankYou = new Label("Thank you for shopping with us!");
        thankYou.getStyleClass().add("billing-invoice-thanks");
        invoicePage.getChildren().addAll(shopDetails, separator(), invoiceHeading, invoiceMetadata,
                separator(), lines, totals, thankYou);
        return invoicePage;
    }

    private Label invoiceColumn(String text, double widthWeight) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(label, Priority.ALWAYS);
        label.setPrefWidth(80 * widthWeight);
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
        boolean printed = job.printPage(createInvoiceLayout(invoice));
        if (printed) {
            if (!job.endJob()) {
                showAlert(Alert.AlertType.ERROR, "Print failed", "The printer could not finish this invoice.");
            }
        } else {
            job.cancelJob();
            showAlert(Alert.AlertType.ERROR, "Print failed", "The invoice could not be sent to the printer.");
        }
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
