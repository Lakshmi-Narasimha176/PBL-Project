package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.DashboardInfo;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.notifications.ui.NotificationsCentreView;
import com.smartstock.desktop.reports.ui.ReportsView;
import com.smartstock.desktop.settings.ui.SettingsView;
import com.smartstock.desktop.settings.service.SettingsService;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.ui.SupplierManagementView;
import com.smartstock.desktop.ui.component.BackendConnectionIndicator;
import com.smartstock.desktop.ui.component.NavigationButton;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.chart.LineChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.net.URL;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.CompletionException;
import javafx.util.StringConverter;

public final class DashboardView extends BorderPane implements DesktopScreen {
    private final BackendConnectionIndicator connectionIndicator;
    private final BackendApi backendApi;
    private ShopProfile profile;
    private final Runnable onLogout;
    private final VBox pageContent = new VBox(26);
    private final List<NavigationButton> navigationButtons = new ArrayList<>();
    private final Label workspaceTitle = new Label("SMARTSTOCK  /  WORKSPACE");
    private Label workspaceOwner;
    private Label workspaceShop;
    private Label overviewDescription;
    private final Map<String, Label> overviewValues = new LinkedHashMap<>();
    private final ComboBox<Integer> chartRange = new ComboBox<>();
    private final Button refreshDashboardButton = new Button("Refresh");
    private Label overviewStatus;
    private Label overviewSummary;
    private VBox trendArea;
    private VBox recentActivity;
    private VBox alertList;
    private long overviewRequest;
    private int dashboardDays = 30;
    private boolean closed;
    private SupplierManagementView supplierManagementView;
    private NotificationsCentreView notificationsCentreView;
    private SettingsView settingsView;

    public DashboardView(BackendApi backendApi, ShopProfile profile, Runnable onLogout) {
        this.backendApi = backendApi;
        this.profile = profile;
        this.onLogout = onLogout;
        getStyleClass().add("app-shell");
        addModuleStylesheet("/com/smartstock/desktop/supplier/supplier.css");
        addModuleStylesheet("/com/smartstock/desktop/notifications/notifications.css");
        addModuleStylesheet("/com/smartstock/desktop/settings/settings.css");
        addModuleStylesheet("/com/smartstock/desktop/module-consistency.css");
        connectionIndicator = new BackendConnectionIndicator(backendApi);
        setLeft(createSidebar());
        setCenter(createWorkspace());
        showOverview();
    }

    @Override
    public void start() {
        connectionIndicator.start();
    }

    @Override
    public DashboardView root() {
        return this;
    }

    @Override
    public void close() {
        closed = true;
        overviewRequest++;
        connectionIndicator.close();
    }

    private VBox createSidebar() {
        VBox sidebar = new VBox(30);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(244);
        sidebar.setMinWidth(220);

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("brand-mark");
        VBox brandText = new VBox(3);
        Label name = new Label("SmartStock");
        name.getStyleClass().add("brand-name");
        Label descriptor = new Label("RETAIL INTELLIGENCE");
        descriptor.getStyleClass().add("brand-descriptor");
        brandText.getChildren().addAll(name, descriptor);
        brand.getChildren().addAll(mark, brandText);

        Label sectionTitle = new Label("WORKSPACE");
        sectionTitle.getStyleClass().add("sidebar-section-title");
        VBox navigation = new VBox(7);
        addNavigationButton(navigation, "Overview", "01", true);
        addNavigationButton(navigation, "Products & inventory", "02", false);
        addNavigationButton(navigation, "Sales", "03", false);
        addNavigationButton(navigation, "Purchases", "04", false);
        addNavigationButton(navigation, "Suppliers", "05", false);
        addNavigationButton(navigation, "Supplier Quotes", "06", false);
        addNavigationButton(navigation, "Reports", "07", false);
        addNavigationButton(navigation, "AI Insights", "08", false);
        addNavigationButton(navigation, "Festivals", "09", false);
        addNavigationButton(navigation, "Market Prices", "10", false);
        addNavigationButton(navigation, "Notifications", "11", false);
        addNavigationButton(navigation, "Settings", "12", false);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        VBox shopSummary = new VBox(5);
        workspaceOwner = new Label(profile.ownerName());
        workspaceOwner.getStyleClass().add("sidebar-owner");
        workspaceShop = new Label(profile.shopName());
        workspaceShop.getStyleClass().add("sidebar-shop");
        workspaceShop.setWrapText(true);
        shopSummary.getChildren().addAll(workspaceOwner, workspaceShop);
        Label workspaceLabel = new Label("SMARTER OPERATIONS\nONE CLEAR VIEW");
        workspaceLabel.getStyleClass().add("sidebar-footer");
        ScrollPane navigationScroll = new ScrollPane(navigation);
        navigationScroll.getStyleClass().add("sidebar-navigation-scroll");
        navigationScroll.setFitToWidth(true);
        navigationScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        navigationScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        navigationScroll.setMinHeight(0);
        VBox.setVgrow(navigationScroll, Priority.ALWAYS);
        sidebar.getChildren().addAll(brand, sectionTitle, navigationScroll, shopSummary, workspaceLabel);
        return sidebar;
    }

    private void addNavigationButton(VBox navigation, String title, String number, boolean selected) {
        NavigationButton button = new NavigationButton(title, number, selected);
        button.setId("workspace-nav-" + title.toLowerCase().replaceAll("[^a-z0-9]+", "-"));
        navigationButtons.add(button);
        button.setOnAction(event -> selectSection(button));
        navigation.getChildren().add(button);
    }

    private BorderPane createWorkspace() {
        BorderPane workspace = new BorderPane();
        workspace.getStyleClass().add("workspace");
        workspace.setTop(createTopBar());

        ScrollPane scrollPane = new ScrollPane(pageContent);
        scrollPane.getStyleClass().add("workspace-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        workspace.setCenter(scrollPane);
        return workspace;
    }

    private HBox createTopBar() {
        HBox topBar = new HBox();
        topBar.getStyleClass().add("top-bar");
        topBar.setSpacing(12);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 42, 0, 42));

        workspaceTitle.getStyleClass().add("top-bar-caption");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Button logoutButton = new Button("Log out");
        logoutButton.getStyleClass().add("logout-button");
        logoutButton.setOnAction(event -> onLogout.run());
        topBar.getChildren().addAll(workspaceTitle, spacer, connectionIndicator, logoutButton);
        return topBar;
    }

    private void selectSection(NavigationButton selected) {
        navigationButtons.forEach(button -> button.setSelected(button == selected));
        workspaceTitle.setText("SMARTSTOCK  /  " + selected.getTitle().toUpperCase());
        if ("Overview".equals(selected.getTitle())) {
            showOverview();
        } else if ("Products & inventory".equals(selected.getTitle())) {
            showProductInventory();
        } else if ("Sales".equals(selected.getTitle())) {
            showBilling();
        } else if ("AI Insights".equals(selected.getTitle())) {
            showAiInsights();
        } else if ("Festivals".equals(selected.getTitle())) {
            showFestivalIntelligence(false);
        } else if ("Market Prices".equals(selected.getTitle())) {
            showFestivalIntelligence(true);
        } else if ("Purchases".equals(selected.getTitle())) {
            pageContent.getChildren().clear();
            pageContent.setPadding(Insets.EMPTY);
            PurchasesView purchasesView = new PurchasesView(backendApi);
            VBox.setVgrow(purchasesView, Priority.ALWAYS);
            pageContent.getChildren().add(purchasesView);
        } else if ("Suppliers".equals(selected.getTitle())) {
            showSuppliers();
        } else if ("Supplier Quotes".equals(selected.getTitle())) {
            showSupplierQuotes();
        } else if ("Reports".equals(selected.getTitle())) {
            showReports();
        } else if ("Notifications".equals(selected.getTitle())) {
            showNotifications();
        } else if ("Settings".equals(selected.getTitle())) {
            showSettings();
        } else {
            showPlaceholder(selected.getTitle());
        }
    }

    private void showProductInventory() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        ProductInventoryView inventoryView = new ProductInventoryView(backendApi);
        VBox.setVgrow(inventoryView, Priority.ALWAYS);
        pageContent.getChildren().add(inventoryView);
    }

    private void showAiInsights() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        AiInsightsView aiView = new AiInsightsView(backendApi);
        VBox.setVgrow(aiView, Priority.ALWAYS);
        pageContent.getChildren().add(aiView);
        aiView.start();
    }

    private void showFestivalIntelligence(boolean marketTab) {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        FestivalMarketIntelligenceView intelligence = new FestivalMarketIntelligenceView(backendApi, marketTab);
        VBox.setVgrow(intelligence, Priority.ALWAYS);
        pageContent.getChildren().add(intelligence);
    }

    private void showBilling() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        BillingView billingView = new BillingView(backendApi);
        VBox.setVgrow(billingView, Priority.ALWAYS);
        pageContent.getChildren().add(billingView);
    }

    private void showReports() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        ReportsView reportsView = new ReportsView(backendApi);
        VBox.setVgrow(reportsView, Priority.ALWAYS);
        pageContent.getChildren().add(reportsView);
    }

    private void showSuppliers() {
        if (supplierManagementView == null) {
            supplierManagementView = new SupplierManagementView(new SupplierService(backendApi), true);
        }
        supplierManagementView.setId("supplier-root");
        supplierManagementView.getStyleClass().add("supplier-integrated");
        showIntegratedModule(supplierManagementView);
    }

    private void showSupplierQuotes() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        SupplierQuotesView quotesView = new SupplierQuotesView(backendApi);
        VBox.setVgrow(quotesView, Priority.ALWAYS);
        pageContent.getChildren().add(quotesView);
    }

    private void showNotifications() {
        if (notificationsCentreView == null) {
            notificationsCentreView = new NotificationsCentreView(backendApi, true);
        }
        showIntegratedModule(notificationsCentreView);
    }

    private void showSettings() {
        if (settingsView == null) {
            settingsView = new SettingsView(
                    new SettingsService(backendApi), true, this::updateOwnerProfile);
        }
        showIntegratedModule(settingsView);
    }

    private void updateOwnerProfile(com.smartstock.desktop.settings.model.ShopProfile updated) {
        profile = new ShopProfile(
                profile.ownerId(),
                updated.getOwnerName(),
                updated.getEmailAddress(),
                profile.shopId(),
                updated.getShopName(),
                updated.getFullAddress());
        if (workspaceOwner != null) {
            workspaceOwner.setText(profile.ownerName());
        }
        if (workspaceShop != null) {
            workspaceShop.setText(profile.shopName());
        }
        if (overviewDescription != null) {
            overviewDescription.setText(
                    "Live inventory, sales, and purchase activity for " + profile.shopName() + ".");
        }
    }

    private void showIntegratedModule(javafx.scene.Node module) {
        pageContent.getChildren().setAll(module);
        pageContent.setPadding(Insets.EMPTY);
        VBox.setVgrow(module, Priority.ALWAYS);
    }

    private void addModuleStylesheet(String resource) {
        URL stylesheet = DashboardView.class.getResource(resource);
        if (stylesheet == null) {
            throw new IllegalStateException("Missing module stylesheet: " + resource);
        }
        getStylesheets().add(stylesheet.toExternalForm());
    }

    private void showOverview() {
        long requestId = ++overviewRequest;
        overviewValues.clear();
        pageContent.getChildren().clear();
        pageContent.setPadding(new Insets(38, 42, 48, 42));

        Label eyebrow = new Label("YOUR BUSINESS, AT A GLANCE");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("Good to see you.");
        heading.getStyleClass().add("page-heading");
        overviewDescription = new Label(
                "Live inventory, sales, and purchase activity for " + profile.shopName() + ".");
        Label description = overviewDescription;
        description.getStyleClass().add("page-description");

        VBox intro = new VBox(9, eyebrow, heading, description);
        chartRange.setId("dashboard-chart-range");
        chartRange.getItems().setAll(7, 30, 90);
        chartRange.setConverter(new StringConverter<>() {
            @Override
            public String toString(Integer days) {
                return days == null ? "" : days + " days";
            }

            @Override
            public Integer fromString(String value) {
                return Integer.parseInt(value.replace(" days", ""));
            }
        });
        chartRange.setValue(dashboardDays);
        chartRange.setOnAction(event -> {
            Integer selectedDays = chartRange.getValue();
            if (selectedDays != null && selectedDays != dashboardDays) {
                dashboardDays = selectedDays;
                showOverview();
            }
        });
        refreshDashboardButton.setId("dashboard-refresh");
        refreshDashboardButton.getStyleClass().add("settings-secondary-button");
        refreshDashboardButton.setOnAction(event -> showOverview());
        HBox rangeControl = new HBox(8, new Label("Chart range"), chartRange, refreshDashboardButton);
        rangeControl.setAlignment(Pos.CENTER_RIGHT);
        HBox headingRow = new HBox(20, intro, new Region(), rangeControl);
        HBox.setHgrow(headingRow.getChildren().get(1), Priority.ALWAYS);
        TilePane metrics = new TilePane();
        metrics.getStyleClass().add("metric-grid");
        metrics.setHgap(16);
        metrics.setVgap(16);
        metrics.setPrefColumns(3);
        metrics.setPrefTileWidth(220);
        metrics.setPrefTileHeight(142);
        metrics.getChildren().addAll(
                createMetricCard("products", "PRODUCTS", "Active products"),
                createMetricCard("inventory-value", "INVENTORY VALUE", "Recorded purchase cost"),
                createMetricCard("sales-today", "SALES TODAY", "Completed transactions"),
                createMetricCard("purchases-today", "PURCHASES TODAY", "Recorded purchase total"),
                createMetricCard("low-stock", "LOW STOCK", "At or below threshold"),
                createMetricCard("out-of-stock", "OUT OF STOCK", "Requires replenishment"));

        overviewStatus = new Label("Loading live shop data…");
        overviewStatus.setId("dashboard-status");
        overviewStatus.getStyleClass().add("page-description");
        overviewSummary = new Label("Inventory and business summary will appear here.");
        overviewSummary.setId("dashboard-summary");
        overviewSummary.getStyleClass().add("setup-description");
        overviewSummary.setWrapText(true);
        HBox summaryCard = createOverviewCard("Business summary", overviewSummary);

        recentActivity = new VBox(8);
        recentActivity.setId("dashboard-recent-activity");
        alertList = new VBox(8);
        alertList.setId("dashboard-alerts");
        HBox recentCard = createOverviewCard("Recent activity", recentActivity);
        HBox alertsCard = createOverviewCard("Alerts", alertList);
        HBox.setHgrow(recentCard, Priority.ALWAYS);
        HBox.setHgrow(alertsCard, Priority.ALWAYS);
        HBox activity = new HBox(16, recentCard, alertsCard);
        activity.setFillHeight(true);
        trendArea = new VBox(16);
        trendArea.setId("dashboard-trends");
        Label loadingTrends = new Label("Loading sales and purchase trends…");
        loadingTrends.getStyleClass().add("setup-description");
        trendArea.getChildren().add(loadingTrends);
        pageContent.getChildren().addAll(headingRow, overviewStatus, metrics, trendArea, summaryCard, activity);
        loadOverview(requestId);
    }

    private VBox createMetricCard(String key, String label, String detail) {
        VBox card = new VBox(16);
        card.getStyleClass().add("metric-card");
        Label title = new Label(label);
        title.getStyleClass().add("metric-title");
        Label value = new Label("--");
        value.getStyleClass().add("metric-value");
        value.setId("dashboard-value-" + key);
        overviewValues.put(key, value);
        Label caption = new Label(detail);
        caption.getStyleClass().add("metric-caption");
        card.getChildren().addAll(title, value, caption);
        return card;
    }

    private HBox createOverviewCard(String titleText, javafx.scene.Node content) {
        HBox card = new HBox(14);
        card.getStyleClass().add("setup-card");
        Label title = new Label(titleText);
        title.getStyleClass().add("setup-title");
        VBox copy = new VBox(10, title, content);
        HBox.setHgrow(copy, Priority.ALWAYS);
        card.getChildren().add(copy);
        return card;
    }

    private void loadOverview(long requestId) {
        try {
            backendApi.dashboard(dashboardDays).whenComplete((data, error) -> Platform.runLater(() -> {
                if (closed || requestId != overviewRequest) return;
                if (error != null || data == null) {
                    String message = error == null ? "The backend returned no dashboard data." : describe(error);
                    overviewStatus.setText("Dashboard unavailable: " + message);
                    overviewStatus.setStyle("-fx-text-fill: #a75434;");
                    showTrendMessage("Trend data is unavailable.");
                    return;
                }
                if (data.inventory() == null || data.sales() == null || data.purchases() == null
                        || data.summary() == null || data.recentTransactions() == null || data.alerts() == null
                        || data.salesTrend() == null || data.purchaseTrend() == null) {
                    overviewStatus.setText("Dashboard unavailable: the backend returned incomplete dashboard data.");
                    overviewStatus.setStyle("-fx-text-fill: #a75434;");
                    showTrendMessage("Trend data is unavailable.");
                    return;
                }
                renderOverview(data);
            }));
        } catch (RuntimeException error) {
            overviewStatus.setText("Dashboard unavailable: " + describe(error));
            overviewStatus.setStyle("-fx-text-fill: #a75434;");
            showTrendMessage("Trend data is unavailable.");
        }
    }

    private void renderOverview(DashboardInfo data) {
        overviewValues.get("products").setText(Long.toString(data.inventory().totalProducts()));
        overviewValues.get("inventory-value").setText(money(data.inventory().purchaseCostInventoryValue()));
        overviewValues.get("sales-today").setText(money(data.sales().todaySales()));
        overviewValues.get("purchases-today").setText(money(data.purchases().todayAmount()));
        overviewValues.get("low-stock").setText(Long.toString(data.inventory().lowStockProducts()));
        overviewValues.get("out-of-stock").setText(Long.toString(data.inventory().outOfStockProducts()));
        overviewStatus.setText("Updated from your authenticated shop records.");
        overviewStatus.setStyle("");

        String costNote = data.inventory().productsWithoutPurchaseCost() == 0
                ? "All stocked products have recorded purchase cost."
                : data.inventory().productsWithoutPurchaseCost() + " stocked product(s) lack purchase cost; "
                        + "they are excluded from inventory valuation.";
        DashboardInfo.BusinessSummary summary = data.summary();
        overviewSummary.setText(costNote + " " + summary.salesInsight() + " " + summary.purchaseInsight()
                + " " + summary.bestSellerInsight());
        renderTrends(data);
        fillRows(recentActivity, data.recentTransactions().stream()
                .map(item -> item.type() + " · " + item.itemSummary() + " · " + money(item.amount())
                        + " · " + item.status()).toList(), "No recent transactions.");
        fillRows(alertList, data.alerts().stream()
                .map(alert -> alert.title() + " — " + alert.detail()).toList(), "No active business alerts.");
    }

    private void renderTrends(DashboardInfo data) {
        List<DashboardInfo.DailyMetric> sales = sortedMetrics(data.salesTrend());
        List<DashboardInfo.DailyMetric> purchases = sortedMetrics(data.purchaseTrend());
        Map<LocalDate, DashboardInfo.DailyMetric> salesByDate = indexByDate(sales);
        Map<LocalDate, DashboardInfo.DailyMetric> purchasesByDate = indexByDate(purchases);
        TreeSet<LocalDate> dates = new TreeSet<>();
        dates.addAll(salesByDate.keySet());
        dates.addAll(purchasesByDate.keySet());

        HBox individualCharts = new HBox(16,
                trendPanel("Daily sales", "dashboard-sales-trend", dates, salesByDate,
                        List.of("Sales"), false),
                trendPanel("Daily purchases", "dashboard-purchase-trend", dates, purchasesByDate,
                        List.of("Purchases"), false));
        HBox.setHgrow(individualCharts.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(individualCharts.getChildren().get(1), Priority.ALWAYS);
        VBox comparison = trendPanel("Sales versus purchases", "dashboard-sales-purchases-trend", dates,
                salesByDate, purchasesByDate, List.of("Sales", "Purchases"), true);
        trendArea.getChildren().setAll(individualCharts, comparison);
    }

    private VBox trendPanel(
            String title,
            String chartId,
            TreeSet<LocalDate> dates,
            Map<LocalDate, DashboardInfo.DailyMetric> first,
            List<String> seriesNames,
            boolean comparison) {
        return trendPanel(title, chartId, dates, first, Map.of(), seriesNames, comparison);
    }

    private VBox trendPanel(
            String title,
            String chartId,
            TreeSet<LocalDate> dates,
            Map<LocalDate, DashboardInfo.DailyMetric> first,
            Map<LocalDate, DashboardInfo.DailyMetric> second,
            List<String> seriesNames,
            boolean comparison) {
        VBox panel = new VBox(10);
        panel.getStyleClass().add("setup-card");
        Label heading = new Label(title);
        heading.getStyleClass().add("setup-title");
        panel.getChildren().add(heading);

        boolean hasActivity = first.values().stream().anyMatch(metric -> metric.amount().signum() > 0)
                || second.values().stream().anyMatch(metric -> metric.amount().signum() > 0);
        if (dates.isEmpty() || !hasActivity) {
            Label emptyState = new Label("No recorded activity in this range.");
            emptyState.getStyleClass().add("setup-description");
            emptyState.setId(chartId + "-empty");
            panel.getChildren().add(emptyState);
            return panel;
        }

        LineChart<Number, Number> chart = createTrendChart(chartId, dates, first, second, seriesNames, comparison);
        panel.getChildren().add(chart);
        return panel;
    }

    private LineChart<Number, Number> createTrendChart(
            String id,
            TreeSet<LocalDate> dates,
            Map<LocalDate, DashboardInfo.DailyMetric> first,
            Map<LocalDate, DashboardInfo.DailyMetric> second,
            List<String> seriesNames,
            boolean comparison) {
        List<LocalDate> orderedDates = List.copyOf(dates);
        NumberAxis dateAxis = new NumberAxis();
        dateAxis.setLabel("Date");
        dateAxis.setAutoRanging(false);
        dateAxis.setLowerBound(0);
        dateAxis.setUpperBound(Math.max(1, orderedDates.size() - 1));
        dateAxis.setTickUnit(Math.max(1, Math.ceil(Math.max(1, orderedDates.size() - 1) / 6.0)));
        dateAxis.setTickLabelFormatter(new StringConverter<>() {
            @Override
            public String toString(Number index) {
                int position = (int) Math.round(index.doubleValue());
                if (position < 0 || position >= orderedDates.size()) {
                    return "";
                }
                LocalDate date = orderedDates.get(position);
                return "%02d-%02d".formatted(date.getMonthValue(), date.getDayOfMonth());
            }

            @Override
            public Number fromString(String value) {
                return 0;
            }
        });

        NumberAxis amountAxis = new NumberAxis();
        amountAxis.setLabel("Amount (₹)");
        amountAxis.setForceZeroInRange(true);
        amountAxis.setTickLabelFormatter(new StringConverter<>() {
            private final DecimalFormat format =
                    new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.ROOT));

            @Override
            public String toString(Number value) {
                return format.format(value);
            }

            @Override
            public Number fromString(String value) {
                return 0;
            }
        });
        LineChart<Number, Number> chart = new LineChart<>(dateAxis, amountAxis);
        chart.setId(id);
        chart.setAccessibleText(seriesNames.size() == 1
                ? seriesNames.getFirst() + " trend for the selected date range."
                : "Daily sales and purchases for the selected date range.");
        chart.setAnimated(false);
        chart.setCreateSymbols(true);
        chart.setLegendVisible(comparison);
        chart.setMinHeight(270);
        chart.setPrefHeight(300);
        chart.getData().add(createSeries(seriesNames.getFirst(), orderedDates, first));
        if (comparison) {
            chart.getData().add(createSeries(seriesNames.get(1), orderedDates, second));
        }
        return chart;
    }

    private static XYChart.Series<Number, Number> createSeries(
            String name,
            List<LocalDate> dates,
            Map<LocalDate, DashboardInfo.DailyMetric> metrics) {
        XYChart.Series<Number, Number> series = new XYChart.Series<>();
        series.setName(name);
        for (int index = 0; index < dates.size(); index++) {
            LocalDate date = dates.get(index);
            DashboardInfo.DailyMetric metric = metrics.get(date);
            BigDecimal amount = metric == null || metric.amount() == null ? BigDecimal.ZERO : metric.amount();
            XYChart.Data<Number, Number> point = new XYChart.Data<>(index, amount.doubleValue());
            String tooltipText = "%s: %s (%d transactions)".formatted(
                    date, money(amount), metric == null ? 0 : metric.transactions());
            point.nodeProperty().addListener((observable, oldNode, node) -> {
                if (node != null) {
                    Tooltip.install(node, new Tooltip(tooltipText));
                }
            });
            series.getData().add(point);
        }
        return series;
    }

    private static List<DashboardInfo.DailyMetric> sortedMetrics(List<DashboardInfo.DailyMetric> metrics) {
        return metrics.stream()
                .filter(metric -> metric.date() != null)
                .sorted(java.util.Comparator.comparing(DashboardInfo.DailyMetric::date))
                .toList();
    }

    private static Map<LocalDate, DashboardInfo.DailyMetric> indexByDate(
            List<DashboardInfo.DailyMetric> metrics) {
        Map<LocalDate, DashboardInfo.DailyMetric> indexed = new LinkedHashMap<>();
        metrics.forEach(metric -> indexed.put(metric.date(), metric));
        return indexed;
    }

    private void showTrendMessage(String message) {
        if (trendArea == null) {
            return;
        }
        Label status = new Label(message);
        status.getStyleClass().add("setup-description");
        trendArea.getChildren().setAll(status);
    }

    private static void fillRows(VBox target, List<String> rows, String emptyMessage) {
        target.getChildren().clear();
        List<String> displayed = rows.isEmpty() ? List.of(emptyMessage) : rows;
        displayed.stream().limit(6).map(Label::new).forEach(label -> {
            label.getStyleClass().add("setup-description");
            label.setWrapText(true);
            target.getChildren().add(label);
        });
    }

    private static String money(BigDecimal amount) {
        DecimalFormat format = new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ROOT));
        return "₹" + format.format(amount == null ? BigDecimal.ZERO : amount);
    }

    private static String describe(Throwable error) {
        Throwable cause = error;
        while ((cause instanceof CompletionException || cause.getCause() != null) && cause.getCause() != null) {
            cause = cause.getCause();
        }
        return cause.getMessage() == null || cause.getMessage().isBlank()
                ? "Unable to load dashboard data." : cause.getMessage();
    }

    private void showPlaceholder(String section) {
        pageContent.getChildren().clear();
        pageContent.setPadding(new Insets(38, 42, 48, 42));

        Label eyebrow = new Label("SMARTSTOCK WORKSPACE");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label(section);
        heading.getStyleClass().add("page-heading");
        Label description = new Label("This section is a navigation placeholder for a future backend workflow.");
        description.getStyleClass().add("page-description");

        VBox placeholder = new VBox(12);
        placeholder.getStyleClass().add("section-placeholder");
        Label title = new Label(section + " workspace");
        title.getStyleClass().add("setup-title");
        Label detail = new Label("No business data or workflow is implemented in this desktop foundation.");
        detail.getStyleClass().add("setup-description");
        detail.setWrapText(true);
        placeholder.getChildren().addAll(title, detail);
        pageContent.getChildren().addAll(eyebrow, heading, description, placeholder);
    }
}
