package com.smartstock.desktop.reports.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.ReportsInfo;
import com.smartstock.desktop.reports.service.ReportsCsvExporter;
import com.smartstock.desktop.reports.service.InventoryValuation;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;
import javafx.print.PrinterJob;
import javafx.stage.FileChooser;
import javafx.stage.Window;

/** Real, authenticated, shop-scoped operational reports. */
public final class ReportsView extends VBox {
    private final BackendApi api;
    private final DatePicker from = new DatePicker(LocalDate.now().minusDays(29));
    private final DatePicker to = new DatePicker(LocalDate.now());
    private final Label status = new Label();
    private final Label profitNotice = new Label();
    private final Label profitSummary = new Label();
    private final TilePane metrics = new TilePane(14, 12);
    private final TabPane tabs = new TabPane();
    private final ComboBox<String> exportTable = new ComboBox<>(FXCollections.observableArrayList(
            "Sales by day", "Sales by payment method", "Best-selling products",
            "Purchases by day", "Purchases by supplier", "Profit and loss", "Inventory valuation"));
    private final TableView<ReportsInfo.Daily> salesDaily = new TableView<>();
    private final TableView<ReportsInfo.Payment> payments = new TableView<>();
    private final TableView<ReportsInfo.ProductSales> bestSellers = new TableView<>();
    private final TableView<ReportsInfo.Daily> purchaseDaily = new TableView<>();
    private final TableView<ReportsInfo.SupplierPurchases> suppliers = new TableView<>();
    private final TableView<InventoryRow> inventory = new TableView<>();
    private final TableView<ProfitRow> profitability = new TableView<>();
    private ReportsInfo current;
    private List<ProductInfo> products = List.of();
    private boolean loading;

    public ReportsView(BackendApi api) {
        this.api = api;
        setId("reports-root");
        getStyleClass().add("reports-root");
        setSpacing(16);
        setPadding(new Insets(32, 38, 38, 38));
        Label eyebrow = new Label("BUSINESS PERFORMANCE");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("Reports");
        heading.getStyleClass().add("page-heading");
        Label subtitle = new Label("Sales, purchasing, profitability, and current inventory from your shop records.");
        subtitle.getStyleClass().add("page-description");
        HBox filters = new HBox(10, new Label("From"), from, new Label("To"), to, refreshButton());
        filters.setAlignment(Pos.CENTER_LEFT);
        Button export = new Button("Export current table CSV");
        export.setOnAction(event -> exportCurrent());
        Button print = new Button("Print current report");
        print.setOnAction(event -> printCurrent());
        print.setId("reports-print-button");
        exportTable.getSelectionModel().selectFirst();
        exportTable.setPromptText("Choose report table");
        HBox actions = new HBox(12, filters, exportTable, export, print);
        actions.setAlignment(Pos.CENTER_LEFT);
        status.setWrapText(true);
        status.setId("reports-status");
        exportTable.setId("reports-export-table");
        tabs.setId("reports-tabs");
        metrics.setPrefColumns(4);
        metrics.setPrefTileWidth(205);
        metrics.setPrefTileHeight(105);
        configureTables();
        tabs.getTabs().setAll(
                tab("Sales", salesTab()), tab("Purchases", purchasesTab()),
                tab("Profit & Loss", profitTab()), tab("Inventory Valuation", inventory));
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        VBox.setVgrow(tabs, Priority.ALWAYS);
        getChildren().addAll(eyebrow, heading, subtitle, actions, status, metrics, profitNotice, tabs);
        refresh();
    }

    private Button refreshButton() {
        Button button = new Button("Refresh");
        button.setOnAction(event -> refresh());
        return button;
    }

    private void configureTables() {
        columns(salesDaily, column("Date", ReportsInfo.Daily::date), column("Billed total (incl. tax)", r -> r.amount()),
                column("Transactions", ReportsInfo.Daily::count));
        columns(payments, column("Payment method", ReportsInfo.Payment::method), column("Billed total (incl. tax)", r -> r.amount()),
                column("Transactions", ReportsInfo.Payment::count));
        columns(bestSellers, column("Product", ReportsInfo.ProductSales::name), column("SKU", ReportsInfo.ProductSales::sku),
                column("Quantity", r -> r.quantity()), column("Line value (before invoice discount/tax)", r -> r.revenue()));
        columns(purchaseDaily, column("Date", ReportsInfo.Daily::date), column("Recorded purchase value", r -> r.amount()),
                column("Purchases", ReportsInfo.Daily::count));
        columns(suppliers, column("Supplier", ReportsInfo.SupplierPurchases::supplier), column("Recorded purchase value", r -> r.amount()),
                column("Purchases", ReportsInfo.SupplierPurchases::count));
        columns(inventory, column("Product", InventoryRow::name), column("SKU", InventoryRow::sku),
                column("Available stock", InventoryRow::stock),
                column("Purchase cost / unit", r -> r.unitCost() == null ? "Unavailable" : r.unitCost()),
                column("Stock valuation", r -> r.valuation() == null ? "Unavailable" : r.valuation()),
                column("Status", InventoryRow::status));
        columns(profitability, column("Product", ProfitRow::name), column("Line revenue before invoice discount", ProfitRow::revenue),
                column("Cost snapshot", ProfitRow::cost), column("Gross profit before invoice discount", ProfitRow::profit));
        for (TableView<?> table : List.of(salesDaily, payments, bestSellers, purchaseDaily, suppliers, inventory, profitability)) {
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            table.setPlaceholder(new Label("No records in this date range."));
            table.setPrefHeight(300);
        }
        salesDaily.setId("reports-sales-daily-table");
        payments.setId("reports-sales-payment-table");
        bestSellers.setId("reports-best-sellers-table");
        purchaseDaily.setId("reports-purchase-daily-table");
        suppliers.setId("reports-suppliers-table");
        inventory.setId("reports-inventory-table");
        profitability.setId("reports-profitability-table");
    }

    @SafeVarargs
    private final <T> void columns(TableView<T> table, ColumnDef<T>... definitions) {
        for (ColumnDef<T> definition : definitions) {
            TableColumn<T, String> column = new TableColumn<>(definition.title());
            column.setCellValueFactory(cell -> new javafx.beans.property.SimpleStringProperty(
                    String.valueOf(definition.value().apply(cell.getValue()))));
            table.getColumns().add(column);
        }
    }

    private static <T> ColumnDef<T> column(String title, Function<T, ?> value) {
        return new ColumnDef<>(title, value);
    }

    private Node salesTab() {
        VBox box = new VBox(12);
        box.getChildren().addAll(chart("Daily billed sales total (including tax)", salesDaily, ReportsInfo.Daily::date,
                r -> r.amount().doubleValue()), salesDaily, payments, bestSellers);
        return box;
    }
    private Node purchasesTab() {
        VBox box = new VBox(12);
        box.getChildren().addAll(chart("Daily recorded purchase value", purchaseDaily, ReportsInfo.Daily::date,
                r -> r.amount().doubleValue()), purchaseDaily, suppliers);
        return box;
    }
    private Node profitTab() {
        VBox box = new VBox(12);
        profitSummary.setWrapText(true);
        box.getChildren().addAll(profitSummary, profitability);
        return box;
    }

    private <T> Node chart(String title, TableView<T> source, Function<T, ?> label, Function<T, Double> value) {
        CategoryAxis x = new CategoryAxis();
        NumberAxis y = new NumberAxis();
        y.setLabel("Amount");
        BarChart<String, Number> chart = new BarChart<>(x, y);
        chart.setTitle(title);
        chart.setLegendVisible(false);
        chart.setAnimated(false);
        chart.setPrefHeight(260);
        Runnable update = () -> {
            XYChart.Series<String, Number> series = new XYChart.Series<>();
            source.getItems().forEach(row -> {
                XYChart.Data<String, Number> point = new XYChart.Data<>(String.valueOf(label.apply(row)), value.apply(row));
                point.nodeProperty().addListener((obs, old, node) -> {
                    if (node != null) Tooltip.install(node, new Tooltip(point.getXValue() + ": " + point.getYValue()));
                });
                series.getData().add(point);
            });
            chart.getData().setAll(series);
        };
        source.itemsProperty().addListener((obs, oldItems, newItems) -> {
            if (newItems != null) newItems.addListener((javafx.collections.ListChangeListener<T>) change -> update.run());
            update.run();
        });
        update.run();
        return chart;
    }

    private static Tab tab(String title, Node content) {
        Tab tab = new Tab(title);
        tab.setContent(content);
        return tab;
    }

    public void refresh() {
        if (loading) return;
        LocalDate start = from.getValue();
        LocalDate end = to.getValue();
        if (start == null || end == null || start.isAfter(end)) {
            status.setText("Choose a valid date range.");
            return;
        }
        loading = true;
        clearDisplayedReport();
        status.setText("Loading reports…");
        Instant startInstant = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endInstant = end.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        var reportFuture = api.reports(startInstant, endInstant);
        var productFuture = api.listProducts("");
        reportFuture.thenCombine(productFuture, (report, catalog) -> new Object[] { report, catalog })
                .whenComplete((result, error) -> Platform.runLater(() -> {
                    loading = false;
                    if (error != null) {
                        status.setText("Could not load reports: " + rootMessage(error));
                        return;
                    }
                    current = (ReportsInfo) result[0];
                    @SuppressWarnings("unchecked") List<ProductInfo> catalog = (List<ProductInfo>) result[1];
                    if (current == null || current.sales() == null || current.purchases() == null
                            || current.sales().revenue() == null || current.sales().byDay() == null
                            || current.sales().byPaymentMethod() == null || current.sales().bestSellers() == null
                            || current.purchases().expenditure() == null || current.purchases().byDay() == null
                            || current.purchases().bySupplier() == null || catalog == null) {
                        status.setText("The backend returned an incomplete Reports response. Refresh and try again.");
                        return;
                    }
                    products = List.copyOf(catalog);
                    render();
                }));
    }

    private void render() {
        ReportsInfo.Sales s = current.sales();
        ReportsInfo.Purchases p = current.purchases();
        salesDaily.setItems(FXCollections.observableArrayList(s.byDay()));
        payments.setItems(FXCollections.observableArrayList(s.byPaymentMethod()));
        bestSellers.setItems(FXCollections.observableArrayList(s.bestSellers()));
        purchaseDaily.setItems(FXCollections.observableArrayList(p.byDay()));
        suppliers.setItems(FXCollections.observableArrayList(p.bySupplier()));
        List<InventoryRow> inventoryRows = products.stream().filter(ProductInfo::active)
                .map(product -> {
                    BigDecimal stock = zero(product.currentStock());
                    BigDecimal unitCost = product.purchasePrice();
                    BigDecimal valuation = unitCost == null ? null
                            : stock.multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
                    return new InventoryRow(product.name(), product.sku() == null ? "" : product.sku(), stock, unitCost, valuation,
                            product.lowStock() ? "Low stock" : "Available");
                }).toList();
        inventory.setItems(FXCollections.observableArrayList(inventoryRows));
        ReportsInfo.ProfitAndLoss profit = current.profitAndLoss();
        List<ReportsInfo.ProductProfitability> productProfit = profit == null || profit.byProduct() == null
                ? List.of() : profit.byProduct();
        profitability.setItems(FXCollections.observableArrayList(productProfit.stream()
                .map(item -> new ProfitRow(item.name(), money(item.lineRevenueBeforeInvoiceDiscount()),
                        item.costOfGoodsSold() == null ? "Unavailable" : money(item.costOfGoodsSold()),
                        item.grossProfitBeforeInvoiceDiscount() == null ? "Unavailable"
                                : money(item.grossProfitBeforeInvoiceDiscount())))
                .toList()));
        long unavailable = inventoryRows.stream().filter(row -> row.valuation() == null).count();
        InventoryValuation.Result valuation = InventoryValuation.calculate(products);
        metrics.getChildren().setAll(
                card("BILLED SALES TOTAL", money(s.revenue()), "Includes tax collected"),
                card("AVERAGE SALE", money(s.transactionCount() == 0 ? BigDecimal.ZERO
                        : s.revenue().divide(BigDecimal.valueOf(s.transactionCount()), 2, RoundingMode.HALF_UP)), "Per transaction"),
                card("RECORDED PURCHASE VALUE", money(p.expenditure()),
                        p.purchaseCount() + " non-cancelled records; may include unreceived orders"),
                card("PRODUCTS WITH STOCK", inventoryRows.stream().filter(row -> row.stock().signum() > 0).count()
                        + " products", "See each product's available quantity below"),
                card("INVENTORY AT COST", money(valuation.knownStockValue()), valuation.complete()
                        ? "Purchase cost valuation" : valuation.productsMissingCost() + " products missing purchase cost"));
        if (current.costOfGoodsSoldAvailable() && profit != null) {
            String netProfitNote = "Net profit is unavailable because the system does not record general expenses.";
            profitSummary.setText("Net sales " + money(profit.revenueExcludingTaxAndDiscount())
                    + " − COGS " + money(profit.costOfGoodsSold()) + " = gross profit " + money(profit.grossProfit())
                    + " (" + profit.grossProfitMarginPercent() + "% margin). " + netProfitNote
                    + " Product rows show line gross profit before invoice-wide discounts.");
            profitNotice.setText("Gross profit uses sale-time product purchase-cost snapshots. Historical lines without a snapshot remain unavailable.");
        } else {
            String reason = current.profitUnavailableReason() == null
                    ? "Cost of goods sold is unavailable for this date range." : current.profitUnavailableReason();
            profitSummary.setText(reason + " Net profit is unavailable because the system does not record general expenses.");
            profitNotice.setText(reason);
        }
        status.setText("Showing " + current.from() + " to (exclusive) " + current.to() + " (UTC). "
                + (unavailable == 0 ? "Inventory valuation complete." : "Inventory valuation is partial because some purchase costs are unavailable."));
    }

    private void clearDisplayedReport() {
        current = null;
        products = List.of();
        salesDaily.getItems().clear();
        payments.getItems().clear();
        bestSellers.getItems().clear();
        purchaseDaily.getItems().clear();
        suppliers.getItems().clear();
        inventory.getItems().clear();
        profitability.getItems().clear();
        metrics.getChildren().clear();
        profitNotice.setText("");
        profitSummary.setText("");
    }

    private VBox card(String title, String value, String detail) {
        VBox card = new VBox(8, new Label(title), new Label(value), new Label(detail));
        card.getStyleClass().add("metric-card");
        return card;
    }

    private void exportCurrent() {
        TableView<?> table = switch (exportTable.getSelectionModel().getSelectedIndex()) {
            case 0 -> salesDaily;
            case 1 -> payments;
            case 2 -> bestSellers;
            case 3 -> purchaseDaily;
            case 4 -> suppliers;
            case 5 -> profitability;
            case 6 -> inventory;
            default -> null;
        };
        if (table == null) { status.setText("Select a report table before exporting."); return; }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export report table");
        chooser.setInitialFileName("smartstock-report.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        Window window = getScene() == null ? null : getScene().getWindow();
        java.io.File file = chooser.showSaveDialog(window);
        if (file == null) return;
        try {
            List<String> header = table.getColumns().stream().map(column -> column.getText()).toList();
            List<List<String>> rows = new ArrayList<>();
            for (Object row : table.getItems()) {
                List<String> cells = new ArrayList<>();
                for (Object rawColumn : table.getColumns()) {
                    @SuppressWarnings("unchecked") TableColumn<Object, ?> column = (TableColumn<Object, ?>) rawColumn;
                    cells.add(String.valueOf(column.getCellObservableValue(row).getValue()));
                }
                rows.add(cells);
            }
            ReportsCsvExporter.write(Path.of(file.toURI()), header, rows);
            status.setText("Exported " + rows.size() + " displayed rows to " + file.getName());
        } catch (IOException | RuntimeException exception) {
            status.setText("Could not export CSV: " + rootMessage(exception));
        }
    }

    private void printCurrent() {
        PrinterJob job = PrinterJob.createPrinterJob();
        if (job == null) {
            status.setText("Could not print reports: no printer is available.");
            return;
        }
        if (job.showPrintDialog(getScene() == null ? null : getScene().getWindow())) {
            try {
                boolean printed = job.printPage(tabs);
                if (!printed) {
                    status.setText("Could not print the current report.");
                    return;
                }
                status.setText("Sent the current report to the printer.");
            } catch (RuntimeException exception) {
                status.setText("Could not print reports: " + rootMessage(exception));
            } finally {
                job.endJob();
            }
        }
    }

    private static BigDecimal zero(BigDecimal value) { return value == null ? BigDecimal.ZERO : value; }
    private static String money(BigDecimal value) {
        return java.text.NumberFormat.getCurrencyInstance(new Locale("en", "IN")).format(value);
    }
    private static String rootMessage(Throwable error) {
        Throwable root = error;
        while ((root instanceof java.util.concurrent.CompletionException
                || root instanceof java.util.concurrent.ExecutionException) && root.getCause() != null) root = root.getCause();
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    private record InventoryRow(String name, String sku, BigDecimal stock, BigDecimal unitCost, BigDecimal valuation, String status) {}
    private record ProfitRow(String name, String revenue, String cost, String profit) {}
    private record ColumnDef<T>(String title, Function<T, ?> value) {}
}
