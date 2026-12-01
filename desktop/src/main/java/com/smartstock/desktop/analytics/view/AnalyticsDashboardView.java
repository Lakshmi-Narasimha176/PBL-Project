package com.smartstock.desktop.analytics.view;

import com.smartstock.desktop.analytics.data.MockDataGenerator;
import com.smartstock.desktop.analytics.data.MockDataset;
import com.smartstock.desktop.analytics.model.AnalyticsSummary;
import com.smartstock.desktop.analytics.model.DailyTrend;
import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.model.InventoryRisk;
import com.smartstock.desktop.analytics.model.MovementClassification;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.ProductPerformance;
import com.smartstock.desktop.analytics.service.InventoryRiskAnalyzer;
import com.smartstock.desktop.analytics.service.SalesAnalyticsService;
import com.smartstock.desktop.analytics.service.StockMovementAnalyzer;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

public final class AnalyticsDashboardView extends BorderPane {
    private static final NumberFormat CURRENCY = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
    private static final DateTimeFormatter DATE_LABEL = DateTimeFormatter.ofPattern("dd MMM");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy");

    private final MockDataGenerator generator = new MockDataGenerator();
    private final SalesAnalyticsService analyticsService = new SalesAnalyticsService();
    private final StockMovementAnalyzer movementAnalyzer = new StockMovementAnalyzer();
    private final InventoryRiskAnalyzer riskAnalyzer = new InventoryRiskAnalyzer();
    private final ComboBox<DateRange> dateRange = new ComboBox<>(
            FXCollections.observableArrayList(DateRange.values()));
    private final ComboBox<String> categoryFilter = new ComboBox<>();
    private final TextField searchField = new TextField();
    private final Label dateLabel = new Label();
    private final Label selectedProductDetail = new Label("Select a product to inspect its period performance.");
    private final Label valuationStock = new Label("—");
    private final Label valuationCost = new Label("—");
    private final Label valuationSelling = new Label("—");
    private final Label valuationPotential = new Label("—");
    private final TilePane kpiGrid = new TilePane();
    private final TableView<ProductPerformance> profitTable = new TableView<>();
    private final TableView<MovementClassification> fastTable = new TableView<>();
    private final TableView<MovementClassification> slowTable = new TableView<>();
    private final TableView<InventoryRisk> riskTable = new TableView<>();
    private final VBox content = new VBox(18);
    private final ScrollPane scrollPane = new ScrollPane(content);
    private final LineChart<String, Number> salesChart = new LineChart<>(new CategoryAxis(), new NumberAxis());
    private final BarChart<String, Number> profitChart = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final BarChart<String, Number> inventoryChart = new BarChart<>(new CategoryAxis(), new NumberAxis());
    private final List<KpiCard> kpiCards = new ArrayList<>();
    private MockDataset dataset;

    public AnalyticsDashboardView() {
        getStyleClass().add("analytics-root");
        dataset = generator.generate(LocalDate.now());
        setLeft(createSidebar());
        setCenter(createMainContent());
        configureCharts();
        configureFilters();
        refreshDashboard();
    }

    private VBox createSidebar() {
        VBox sidebar = new VBox(10);
        sidebar.getStyleClass().add("analytics-sidebar");
        sidebar.setPrefWidth(215);

        HBox brand = new HBox(10);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("analytics-brand-mark");
        VBox brandCopy = new VBox(2);
        Label name = new Label("SmartStock");
        name.getStyleClass().add("analytics-brand-name");
        Label caption = new Label("RETAIL ANALYTICS");
        caption.getStyleClass().add("analytics-brand-caption");
        brandCopy.getChildren().addAll(name, caption);
        brand.getChildren().addAll(mark, brandCopy);

        Label section = new Label("WORKSPACE");
        section.getStyleClass().add("analytics-nav-caption");
        VBox navigation = new VBox(6);
        navigation.getChildren().addAll(
                navButton("Overview", "overview-section"),
                navButton("Sales & purchases", "trend-section"),
                navButton("Product profit & loss", "profit-section"),
                navButton("Stock movement", "movement-section"),
                navButton("Inventory valuation", "valuation-section"),
                navButton("Risk monitoring", "risk-section"));
        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label shopTitle = new Label("SAMPLE SHOP");
        shopTitle.getStyleClass().add("analytics-nav-caption");
        Label shopName = new Label("SmartStock Market");
        shopName.getStyleClass().add("analytics-shop-name");
        shopName.setWrapText(true);
        Label sampleBadge = new Label("MOCK DATA ONLY");
        sampleBadge.getStyleClass().add("analytics-sample-badge");
        sidebar.getChildren().addAll(brand, new Separator(), section, navigation,
                spacer, shopTitle, shopName, sampleBadge);
        return sidebar;
    }

    private Button navButton(String title, String sectionId) {
        Button button = new Button(title);
        button.getStyleClass().add("analytics-nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> scrollToSection(sectionId));
        return button;
    }

    private BorderPane createMainContent() {
        BorderPane main = new BorderPane();
        main.getStyleClass().add("analytics-main");
        main.setTop(createHeader());

        scrollPane.getStyleClass().add("analytics-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        content.getStyleClass().add("analytics-content");
        content.setPadding(new Insets(22, 28, 36, 28));
        content.getChildren().addAll(
                createOverviewSection(),
                createTrendSection(),
                createProfitSection(),
                createMovementSection(),
                createValuationSection(),
                createRiskSection());
        main.setCenter(scrollPane);
        return main;
    }

    private VBox createHeader() {
        VBox header = new VBox(10);
        header.getStyleClass().add("analytics-header");
        HBox titleRow = new HBox(12);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        VBox titles = new VBox(4);
        Label heading = new Label("Business dashboard");
        heading.getStyleClass().add("analytics-page-title");
        Label subtitle = new Label("Sales, margin and stock health at a glance");
        subtitle.getStyleClass().add("analytics-muted");
        titles.getChildren().addAll(heading, subtitle);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        dateLabel.getStyleClass().add("analytics-header-date");
        titleRow.getChildren().addAll(titles, spacer, dateLabel);

        HBox filters = new HBox(9);
        filters.setAlignment(Pos.CENTER_LEFT);
        dateRange.setValue(DateRange.DAYS_30);
        dateRange.setId("date-range-filter");
        dateRange.getStyleClass().add("analytics-filter");
        dateRange.setPrefWidth(110);
        categoryFilter.setId("category-filter");
        categoryFilter.setPrefWidth(155);
        categoryFilter.getStyleClass().add("analytics-filter");
        searchField.setPromptText("Find product or SKU");
        searchField.setId("product-search");
        searchField.getStyleClass().add("analytics-search");
        searchField.setPrefWidth(175);
        Button refresh = new Button("Refresh sample");
        refresh.getStyleClass().add("analytics-primary-button");
        refresh.setOnAction(event -> {
            dataset = generator.generate(LocalDate.now());
            dateLabel.setText(LocalDate.now().format(DATE_TIME));
            refreshDashboard();
        });
        filters.getChildren().addAll(dateRange, categoryFilter, searchField, refresh);
        header.getChildren().addAll(titleRow, filters);
        return header;
    }

    private VBox createOverviewSection() {
        VBox section = section("overview-section", "Business summary",
                "Mock transactions are recalculated for the selected date range and product filters.");
        kpiGrid.setHgap(12);
        kpiGrid.setVgap(12);
        kpiGrid.setPrefColumns(3);
        kpiGrid.setPrefTileWidth(220);
        kpiGrid.setPrefTileHeight(118);
        String[][] definitions = {
                {"TOTAL SALES", "Previous equivalent period"},
                {"TOTAL PURCHASES", "Purchase expenditure"},
                {"GROSS PROFIT", "Net sales less cost of goods sold"},
                {"GROSS MARGIN", "Gross profit / net sales"},
                {"INVENTORY COST VALUE", "Current purchase-cost valuation"},
                {"LOW STOCK PRODUCTS", "Below configured minimum"}
        };
        for (String[] definition : definitions) {
            KpiCard card = new KpiCard(definition[0], definition[1]);
            kpiCards.add(card);
            kpiGrid.getChildren().add(card);
        }
        Label notes = new Label("Realized sales profit is separate from potential profit on unsold inventory.");
        notes.getStyleClass().add("analytics-footnote");
        notes.setWrapText(true);
        section.getChildren().addAll(kpiGrid, notes);
        return section;
    }

    private VBox createTrendSection() {
        VBox section = section("trend-section", "Sales & purchase trends",
                "Daily net sales and purchase expenditure from the same generated transaction set.");
        salesChart.setId("sales-trend-chart");
        configureChart(salesChart, "Date", "Amount (₹)", "analytics-line-chart");
        salesChart.setPrefHeight(300);
        VBox chartCard = chartCard("Sales versus purchases", salesChart);
        section.getChildren().add(chartCard);
        return section;
    }

    private VBox createProfitSection() {
        VBox section = section("profit-section", "Product profitability",
                "Revenue includes discounts and returns; COGS uses net units sold at mock purchase cost.");
        configureChart(profitChart, "Product", "Gross profit / loss (₹)", "analytics-profit-chart");
        profitChart.setId("profit-chart");
        profitChart.setPrefHeight(265);
        VBox chartCard = chartCard("Highest and lowest gross profit", profitChart);

        configurePerformanceTable();
        profitTable.setId("profit-table");
        selectedProductDetail.setId("selected-product-detail");
        profitTable.setPrefHeight(315);
        selectedProductDetail.getStyleClass().add("analytics-detail");
        selectedProductDetail.setWrapText(true);
        VBox tableCard = chartCard("Product-wise profit and loss", profitTable);
        tableCard.getChildren().add(selectedProductDetail);
        section.getChildren().addAll(chartCard, tableCard);
        return section;
    }

    private VBox createMovementSection() {
        VBox section = section("movement-section", "Fast and slow movers",
                "Fast: at least 0.40 units/day. Slow: below 0.10 units/day and no sale for 21+ days.");
        configureMovementTable(fastTable);
        configureMovementTable(slowTable);
        fastTable.setPrefHeight(250);
        slowTable.setPrefHeight(250);
        Tab fastTab = new Tab("Fast-moving", fastTable);
        Tab slowTab = new Tab("Slow-moving", slowTable);
        fastTab.setClosable(false);
        slowTab.setClosable(false);
        TabPane tabs = new TabPane(fastTab, slowTab);
        tabs.getStyleClass().add("analytics-tabs");
        VBox card = chartCard("Movement based on selected period velocity", tabs);
        section.getChildren().add(card);
        return section;
    }

    private VBox createValuationSection() {
        VBox section = section("valuation-section", "Inventory valuation",
                "Current stock valuation is potential value; it is not realized sales profit.");
        configureChart(inventoryChart, "Product category", "Purchase-cost value (₹)", "analytics-inventory-chart");
        inventoryChart.setId("inventory-chart");
        inventoryChart.setPrefHeight(290);
        VBox chartCard = chartCard("Inventory cost value by category", inventoryChart);
        Label definition = new Label(
                "Cost = stock × purchase cost. Selling value = stock × current selling price. "
                        + "Potential gross profit = selling value − cost.");
        definition.getStyleClass().add("analytics-footnote");
        definition.setWrapText(true);
        HBox values = new HBox(14,
                valuationMetric("STOCK UNITS", valuationStock),
                valuationMetric("COST VALUE", valuationCost),
                valuationMetric("SELLING VALUE", valuationSelling),
                valuationMetric("POTENTIAL PROFIT", valuationPotential));
        values.getStyleClass().add("analytics-valuation-metrics");
        chartCard.getChildren().addAll(values, definition);
        section.getChildren().add(chartCard);
        return section;
    }

    private VBox createRiskSection() {
        VBox section = section("risk-section", "Inventory risk monitoring",
                "Illustrative estimates from mock stock, 90-day sales velocity, supplier lead time and sample expiry dates.");
        configureRiskTable();
        riskTable.setId("risk-table");
        riskTable.setPrefHeight(360);
        Label note = new Label("These are sample calculations, not live inventory alerts or demand forecasts.");
        note.getStyleClass().add("analytics-footnote");
        note.setWrapText(true);
        section.getChildren().addAll(chartCard("Stock and expiry signals", riskTable), note);
        return section;
    }

    private VBox section(String id, String title, String subtitle) {
        VBox section = new VBox(11);
        section.setId(id);
        section.getStyleClass().add("analytics-section");
        Label heading = new Label(title);
        heading.getStyleClass().add("analytics-section-title");
        Label description = new Label(subtitle);
        description.getStyleClass().add("analytics-section-description");
        description.setWrapText(true);
        section.getChildren().addAll(heading, description);
        return section;
    }

    private VBox chartCard(String title, Node content) {
        VBox card = new VBox(10);
        card.getStyleClass().add("analytics-card");
        Label heading = new Label(title);
        heading.getStyleClass().add("analytics-card-title");
        VBox.setVgrow(content, Priority.ALWAYS);
        card.getChildren().addAll(heading, content);
        return card;
    }

    private void configureFilters() {
        dateLabel.setText(dataset.asOfDate().format(DATE_TIME));
        categoryFilter.getItems().setAll("All categories");
        dataset.products().stream().map(Product::category).distinct().sorted()
                .forEach(categoryFilter.getItems()::add);
        categoryFilter.getSelectionModel().selectFirst();
        dateRange.valueProperty().addListener((observable, previous, value) -> refreshDashboard());
        categoryFilter.valueProperty().addListener((observable, previous, value) -> refreshDashboard());
        searchField.textProperty().addListener((observable, previous, value) -> refreshDashboard());
    }

    private void configureCharts() {
        salesChart.setAnimated(false);
        profitChart.setAnimated(false);
        inventoryChart.setAnimated(false);
        salesChart.setCreateSymbols(false);
        salesChart.setLegendVisible(true);
        profitChart.setLegendVisible(false);
        inventoryChart.setLegendVisible(false);
        salesChart.setTitle(null);
        profitChart.setTitle(null);
        inventoryChart.setTitle(null);
    }

    private void configureChart(BarChart<String, Number> chart, String xLabel, String yLabel, String styleClass) {
        chart.getStyleClass().add(styleClass);
        chart.setAnimated(false);
        chart.setLegendVisible(false);
        chart.setCategoryGap(12);
        chart.setBarGap(4);
        chart.setTitle(null);
        chart.getXAxis().setLabel(xLabel);
        chart.getYAxis().setLabel(yLabel);
        chart.setMinHeight(190);
    }

    private void configureChart(LineChart<String, Number> chart, String xLabel, String yLabel, String styleClass) {
        chart.getStyleClass().add(styleClass);
        chart.setAnimated(false);
        chart.setCreateSymbols(false);
        chart.setLegendVisible(true);
        chart.setTitle(null);
        chart.getXAxis().setLabel(xLabel);
        chart.getYAxis().setLabel(yLabel);
        chart.setMinHeight(220);
    }

    private void configurePerformanceTable() {
        profitTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        profitTable.setPlaceholder(new Label("No matching products."));
        profitTable.getColumns().setAll(List.of(
                column("Product", 1.5, item -> item.product().name()),
                column("Units", 0.6, item -> Integer.toString(item.netUnitsSold())),
                column("Revenue", 1.0, item -> money(item.revenue())),
                column("COGS", 1.0, item -> money(item.costOfGoodsSold())),
                column("Gross profit / loss", 1.15, item -> money(item.grossProfit())),
                column("Margin", 0.7, item -> percent(item.grossMarginPercent()))));
        profitTable.getSelectionModel().selectedItemProperty().addListener((observable, previous, selected) -> {
            if (selected == null) {
                selectedProductDetail.setText("Select a product to inspect its period performance.");
            } else {
                selectedProductDetail.setText(String.format(
                        Locale.ROOT,
                        "%s  |  %s  |  %d sale days  |  average %s units/day  |  last sale %s",
                        selected.product().name(),
                        selected.product().sku(),
                        selected.saleDays(),
                        selected.averageDailySales().setScale(2, java.math.RoundingMode.HALF_UP),
                        selected.lastSaleDate() == null ? "none in sample" : selected.lastSaleDate()));
            }
        });
        profitTable.setRowFactory(table -> new javafx.scene.control.TableRow<>() {
            @Override
            protected void updateItem(ProductPerformance item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("analytics-profit-loss-row");
                if (!empty && item != null && item.grossProfit().signum() < 0) {
                    getStyleClass().add("analytics-profit-loss-row");
                }
            }
        });
    }

    private void configureMovementTable(TableView<MovementClassification> table) {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No products meet this movement rule."));
        table.getColumns().setAll(List.of(
                column("Product", 1.35, item -> item.product().name()),
                column("Units sold", 0.75, item -> Integer.toString(item.unitsSold())),
                column("Sale days", 0.7, item -> Integer.toString(item.saleDays())),
                column("Current stock", 0.9, item -> quantity(item.currentStock())),
                column("Avg / day", 0.75, item -> item.averageDailySales().setScale(
                        2, java.math.RoundingMode.HALF_UP).toPlainString()),
                column("Last sale", 0.9, item -> item.lastSaleDate() == null
                        ? "No sale in sample"
                        : item.lastSaleDate().format(DATE_LABEL)),
                column("Days since", 0.7, item -> Long.toString(item.daysSinceLastSale()))));
    }

    private void configureRiskTable() {
        riskTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        riskTable.setPlaceholder(new Label("No risk signals for these filters."));
        riskTable.getColumns().setAll(List.of(
                column("Risk", 0.85, item -> item.riskType()),
                column("Level", 0.65, item -> item.level().toString()),
                column("Product", 1.25, item -> item.product().name()),
                column("Category", 0.9, item -> item.product().category()),
                column("Signal", 2.4, InventoryRisk::detail)));
        riskTable.setRowFactory(table -> new javafx.scene.control.TableRow<>() {
            @Override
            protected void updateItem(InventoryRisk item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("analytics-risk-critical", "analytics-risk-high",
                        "analytics-risk-medium", "analytics-risk-low");
                if (!empty && item != null) {
                    getStyleClass().add("analytics-risk-" + item.level().name().toLowerCase(Locale.ROOT));
                }
            }
        });
    }

    private <T> TableColumn<T, String> column(
            String title,
            double widthWeight,
            Function<T, String> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(80 * widthWeight);
        return column;
    }

    private void refreshDashboard() {
        if (dataset == null || dateRange.getValue() == null) {
            return;
        }
        String category = categoryFilter.getValue();
        String search = searchField.getText();
        DateRange range = dateRange.getValue();
        AnalyticsSummary summary = analyticsService.summarize(dataset, range, category, search);
        List<ProductPerformance> performance =
                analyticsService.productPerformance(dataset, range, category, search);
        updateKpis(summary);
        updateValuation(summary);
        updateSalesChart(summary.dailyTrends(), range);
        updateProfitChart(performance);
        updateInventoryChart(summary.categoryInventoryCost());
        profitTable.getItems().setAll(performance.stream()
                .sorted(Comparator.comparing(ProductPerformance::grossProfit).reversed())
                .toList());
        fastTable.getItems().setAll(movementAnalyzer.fastMoving(dataset, range, category, search));
        slowTable.getItems().setAll(movementAnalyzer.slowMoving(dataset, range, category, search));
        riskTable.getItems().setAll(riskAnalyzer.analyze(dataset, category, search));
    }

    private HBox valuationMetric(String title, Label value) {
        VBox metric = new VBox(5);
        metric.getStyleClass().add("analytics-valuation-metric");
        Label label = new Label(title);
        label.getStyleClass().add("analytics-kpi-title");
        value.getStyleClass().add("analytics-valuation-value");
        metric.getChildren().addAll(label, value);
        HBox.setHgrow(metric, Priority.ALWAYS);
        return new HBox(metric);
    }

    private void updateValuation(AnalyticsSummary summary) {
        valuationStock.setText(quantity(summary.totalStock()) + " units");
        valuationCost.setText(money(summary.inventoryCostValue()));
        valuationSelling.setText(money(summary.inventorySellingValue()));
        valuationPotential.setText(money(summary.potentialInventoryProfit()));
    }

    private void updateKpis(AnalyticsSummary summary) {
        boolean priorPeriodAvailable = dateRange.getValue() != DateRange.DAYS_90;
        kpiCards.get(0).setValue(money(summary.sales()),
                comparison(summary.sales(), summary.previousSales(), priorPeriodAvailable), true);
        kpiCards.get(1).setValue(money(summary.purchases()),
                comparison(summary.purchases(), summary.previousPurchases(), priorPeriodAvailable), false);
        kpiCards.get(2).setValue(money(summary.grossProfit()),
                comparison(summary.grossProfit(), summary.previousGrossProfit(), priorPeriodAvailable), true);
        kpiCards.get(3).setValue(percent(summary.grossMarginPercent()),
                "Current selected-period gross margin", true);
        kpiCards.get(4).setValue(money(summary.inventoryCostValue()),
                money(summary.inventorySellingValue()) + " estimated selling value", true);
        kpiCards.get(5).setValue(Long.toString(summary.lowStockProducts()),
                quantity(summary.totalStock()) + " total units in filtered stock", true);
    }

    private void updateSalesChart(List<DailyTrend> trends, DateRange range) {
        salesChart.getData().clear();
        XYChart.Series<String, Number> sales = new XYChart.Series<>();
        sales.setName("Net sales");
        XYChart.Series<String, Number> purchases = new XYChart.Series<>();
        purchases.setName("Purchases");
        Map<String, BigDecimal[]> buckets = new java.util.LinkedHashMap<>();
        for (DailyTrend trend : trends) {
            String key;
            if (range.numberOfDays() >= 90) {
                key = trend.date().format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));
            } else if (range.numberOfDays() >= 30) {
                int bucket = (int) java.time.temporal.ChronoUnit.DAYS.between(
                        range.startDate(dataset.asOfDate()), trend.date()) / 7;
                key = "Week " + (bucket + 1);
            } else {
                key = trend.date().format(DATE_LABEL);
            }
            BigDecimal[] amounts = buckets.computeIfAbsent(
                    key, ignored -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            amounts[0] = amounts[0].add(trend.sales());
            amounts[1] = amounts[1].add(trend.purchases());
        }
        buckets.forEach((label, amounts) -> {
            sales.getData().add(new XYChart.Data<>(label, amounts[0].doubleValue()));
            purchases.getData().add(new XYChart.Data<>(label, amounts[1].doubleValue()));
        });
        salesChart.getData().setAll(sales, purchases);
        sales.getData().forEach(data -> installTooltip(data,
                "Net sales", money(BigDecimal.valueOf(data.getYValue().doubleValue()))));
        purchases.getData().forEach(data -> installTooltip(data,
                "Purchases", money(BigDecimal.valueOf(data.getYValue().doubleValue()))));
        salesChart.setTitle(range.numberOfDays() >= 90
                ? "Monthly totals within selected range"
                : range.numberOfDays() >= 30 ? "Weekly totals within selected range" : "Daily totals");
    }

    private void updateProfitChart(List<ProductPerformance> performance) {
        profitChart.getData().clear();
        XYChart.Series<String, Number> profits = new XYChart.Series<>();
        profits.setName("Gross profit / loss");
        performance.stream()
                .filter(item -> item.revenue().signum() > 0 && item.grossProfit().signum() >= 0)
                .sorted(Comparator.comparing(ProductPerformance::grossProfit).reversed())
                .limit(6)
                .forEach(item -> profits.getData().add(
                        new XYChart.Data<>(item.product().name(), item.grossProfit().doubleValue())));
        performance.stream()
                .filter(item -> item.revenue().signum() > 0 && item.grossProfit().signum() < 0)
                .sorted(Comparator.comparing(ProductPerformance::grossProfit))
                .limit(4)
                .forEach(item -> profits.getData().add(
                        new XYChart.Data<>(item.product().name(), item.grossProfit().doubleValue())));
        profitChart.getData().setAll(profits);
        profits.getData().forEach(data -> installTooltip(data,
                data.getXValue(), money(BigDecimal.valueOf(data.getYValue().doubleValue()))));
        profitChart.setTitle(performance.stream().anyMatch(item -> item.grossProfit().signum() < 0)
                ? "Top earners and loss-making products"
                : "Top gross-profit products");
    }

    private void updateInventoryChart(Map<String, BigDecimal> categories) {
        inventoryChart.getData().clear();
        XYChart.Series<String, Number> values = new XYChart.Series<>();
        categories.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> values.getData().add(
                        new XYChart.Data<>(entry.getKey(), entry.getValue().doubleValue())));
        inventoryChart.getData().add(values);
        values.getData().forEach(data -> installTooltip(data,
                data.getXValue(), money(BigDecimal.valueOf(data.getYValue().doubleValue()))));
    }

    private void installTooltip(XYChart.Data<String, Number> data, String label, String value) {
        Node node = data.getNode();
        if (node != null) {
            Tooltip.install(node, new Tooltip(label + ": " + value));
            return;
        }
        data.nodeProperty().addListener((observable, previous, updatedNode) -> {
            if (updatedNode != null) {
                Tooltip.install(updatedNode, new Tooltip(label + ": " + value));
            }
        });
    }

    private String comparison(BigDecimal current, BigDecimal previous, boolean baselineAvailable) {
        if (!baselineAvailable) {
            return "Previous period is outside the 90-day sample window";
        }
        if (previous.signum() == 0) {
            return current.signum() == 0 ? "No activity in either period" : "New activity vs previous period";
        }
        BigDecimal change = current.subtract(previous)
                .multiply(BigDecimal.valueOf(100))
                .divide(previous.abs(), 1, java.math.RoundingMode.HALF_UP);
        return (change.signum() > 0 ? "Up " : change.signum() < 0 ? "Down " : "")
                + change.abs().toPlainString() + "% vs previous period";
    }

    private void scrollToSection(String sectionId) {
        Node section = content.lookup("#" + sectionId);
        if (section == null) {
            return;
        }
        Platform.runLater(() -> {
            double totalHeight = content.getBoundsInLocal().getHeight() - scrollPane.getViewportBounds().getHeight();
            if (totalHeight > 0) {
                double target = section.getBoundsInParent().getMinY() / totalHeight;
                scrollPane.setVvalue(Math.max(0, Math.min(1, target)));
            }
        });
    }

    private String money(BigDecimal value) {
        return CURRENCY.format(value);
    }

    private String percent(BigDecimal value) {
        return value.setScale(1, java.math.RoundingMode.HALF_UP).toPlainString() + "%";
    }

    private String quantity(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static final class KpiCard extends VBox {
        private final Label value = new Label();
        private final Label comparison = new Label();

        private KpiCard(String title, String subtitle) {
            setSpacing(8);
            getStyleClass().add("analytics-kpi-card");
            Label titleLabel = new Label(title);
            titleLabel.getStyleClass().add("analytics-kpi-title");
            value.getStyleClass().add("analytics-kpi-value");
            comparison.getStyleClass().add("analytics-kpi-comparison");
            comparison.setWrapText(true);
            Label description = new Label(subtitle);
            description.getStyleClass().add("analytics-kpi-description");
            description.setWrapText(true);
            getChildren().addAll(titleLabel, value, comparison, description);
        }

        private void setValue(String formattedValue, String formattedComparison, boolean increaseIsFavorable) {
            value.setText(formattedValue);
            comparison.setText(formattedComparison);
            comparison.getStyleClass().removeAll(
                    "analytics-kpi-positive", "analytics-kpi-negative", "analytics-kpi-neutral");
            if (formattedComparison.startsWith("Up ")) {
                comparison.getStyleClass().add(increaseIsFavorable
                        ? "analytics-kpi-positive"
                        : "analytics-kpi-negative");
            } else if (formattedComparison.startsWith("Down ")) {
                comparison.getStyleClass().add(increaseIsFavorable
                        ? "analytics-kpi-negative"
                        : "analytics-kpi-positive");
            } else {
                comparison.getStyleClass().add("analytics-kpi-neutral");
            }
        }
    }
}
