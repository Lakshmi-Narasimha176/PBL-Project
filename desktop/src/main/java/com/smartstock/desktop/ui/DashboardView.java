package com.smartstock.desktop.ui;

import java.math.BigDecimal;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionException;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.DashboardInfo;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.notifications.ui.NotificationsCentreView;
import com.smartstock.desktop.reports.ui.ReportsView;
import com.smartstock.desktop.settings.ui.SettingsView;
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
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

public final class DashboardView extends BorderPane implements DesktopScreen {
    private final BackendConnectionIndicator connectionIndicator;
    private final BackendApi backendApi;
    private final ShopProfile profile;
    private final Runnable onLogout;
    private final VBox pageContent = new VBox(26);
    private final List<NavigationButton> navigationButtons = new ArrayList<>();
    private final Label workspaceTitle = new Label("SMARTSTOCK  /  WORKSPACE");
    private final Map<String, Label> overviewValues = new LinkedHashMap<>();
    private Label overviewStatus;
    private Label overviewSummary;
    private VBox recentActivity;
    private VBox alertList;
    private VBox unitStock;
    private long overviewRequest;
    private long overviewDataRequest;
    private boolean closed;
    private SupplierManagementView supplierManagementView;
    private PurchaseManagementView purchaseManagementView;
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
        overviewDataRequest++;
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
        addNavigationButton(navigation, "Reports", "06", false);
        addNavigationButton(navigation, "AI Insights", "07", false);
        addNavigationButton(navigation, "Notifications", "08", false);
        addNavigationButton(navigation, "Settings", "09", false);

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        VBox shopSummary = new VBox(5);
        Label owner = new Label(profile.ownerName());
        owner.getStyleClass().add("sidebar-owner");
        Label shop = new Label(profile.shopName());
        shop.getStyleClass().add("sidebar-shop");
        shop.setWrapText(true);
        shopSummary.getChildren().addAll(owner, shop);
        Label workspaceLabel = new Label("SMARTER OPERATIONS\nONE CLEAR VIEW");
        workspaceLabel.getStyleClass().add("sidebar-footer");
        sidebar.getChildren().addAll(brand, sectionTitle, navigation, spacer, shopSummary, workspaceLabel);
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
        } else if ("Purchases".equals(selected.getTitle())) {
            showPurchases();
        } else if ("AI Insights".equals(selected.getTitle())) {
            showAiInsights();
        } else if ("Suppliers".equals(selected.getTitle())) {
            showSuppliers();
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

    private void showBilling() {
        pageContent.getChildren().clear();
        pageContent.setPadding(Insets.EMPTY);
        BillingView billingView = new BillingView(backendApi);
        VBox.setVgrow(billingView, Priority.ALWAYS);
        pageContent.getChildren().add(billingView);
    }

    private void showPurchases() {
        if (purchaseManagementView == null) {
            purchaseManagementView = new PurchaseManagementView(backendApi);
        }
        showIntegratedModule(purchaseManagementView);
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

    private void showNotifications() {
        if (notificationsCentreView == null) {
            notificationsCentreView = new NotificationsCentreView(backendApi, true);
        }
        showIntegratedModule(notificationsCentreView);
    }

    private void showSettings() {
        if (settingsView == null) {
            settingsView = new SettingsView(true);
        }
        showIntegratedModule(settingsView);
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
        Label description = new Label("Live inventory, sales, and purchase activity for " + profile.shopName() + ".");
        description.getStyleClass().add("page-description");

        VBox intro = new VBox(9, eyebrow, heading, description);
        ComboBox<Integer> chartRange = new ComboBox<>();
        chartRange.setId("dashboard-range");
        chartRange.getItems().setAll(7, 30, 90);
        chartRange.setValue(30);
        chartRange.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Integer days) { return days == null ? "30 days" : days + " days"; }
            @Override public Integer fromString(String value) { return Integer.valueOf(value.replace(" days", "")); }
        });
        Button refreshButton = new Button("Refresh");
        refreshButton.setId("dashboard-refresh");
        refreshButton.setOnAction(event -> loadOverview(requestId, chartRange.getValue()));
        chartRange.setOnAction(event -> loadOverview(requestId, chartRange.getValue()));
        HBox controls = new HBox(8, new Label("Chart range"), chartRange, refreshButton);
        controls.setAlignment(Pos.CENTER_LEFT);
        intro.getChildren().add(controls);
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
                createMetricCard("sales-month", "SALES THIS MONTH", "Completed sales total"),
                createMetricCard("purchases-today", "PURCHASES TODAY", "Recorded purchase total"),
                createMetricCard("purchases-month", "PURCHASES THIS MONTH", "Non-cancelled records"),
                createMetricCard("purchase-count", "PURCHASE RECORDS", "Non-cancelled invoices"),
                createMetricCard("pending-receipts", "PENDING RECEIPTS", "Ordered or partly received"),
                createMetricCard("selling-potential", "SELLING POTENTIAL", "Not realized revenue"),
                createMetricCard("low-stock", "LOW STOCK", "At or below threshold"),
                createMetricCard("out-of-stock", "OUT OF STOCK", "Requires replenishment"),
                createMetricCard("missing-cost", "MISSING COST", "Stocked products without cost"));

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
        unitStock = new VBox(8);
        unitStock.setId("dashboard-stock-by-unit");
        HBox recentCard = createOverviewCard("Recent activity", recentActivity);
        HBox alertsCard = createOverviewCard("Alerts", alertList);
        HBox unitsCard = createOverviewCard("Inventory by unit", unitStock);
        HBox.setHgrow(recentCard, Priority.ALWAYS);
        HBox.setHgrow(alertsCard, Priority.ALWAYS);
        HBox.setHgrow(unitsCard, Priority.ALWAYS);
        HBox activity = new HBox(16, recentCard, alertsCard, unitsCard);
        activity.setFillHeight(true);
        pageContent.getChildren().addAll(intro, overviewStatus, metrics, summaryCard, activity);
        loadOverview(requestId, chartRange.getValue());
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

    private void loadOverview(long requestId, int days) {
        long dataRequestId = ++overviewDataRequest;
        overviewValues.values().forEach(value -> value.setText("--"));
        overviewSummary.setText("Loading authenticated shop summary…");
        overviewStatus.setText("Loading live shop data…");
        recentActivity.getChildren().clear();
        alertList.getChildren().clear();
        unitStock.getChildren().clear();
        try {
            backendApi.dashboard(days).whenComplete((data, error) -> Platform.runLater(() -> {
                if (closed || requestId != overviewRequest || dataRequestId != overviewDataRequest) return;
                if (error != null || data == null) {
                    String message = error == null ? "The backend returned no dashboard data." : describe(error);
                    overviewStatus.setText("Dashboard unavailable: " + message);
                    overviewStatus.setStyle("-fx-text-fill: #a75434;");
                    return;
                }
                if (data.inventory() == null || data.sales() == null || data.purchases() == null
                        || data.summary() == null || data.recentTransactions() == null || data.alerts() == null) {
                    overviewStatus.setText("Dashboard unavailable: the backend returned incomplete dashboard data.");
                    overviewStatus.setStyle("-fx-text-fill: #a75434;");
                    return;
                }
                renderOverview(data);
            }));
        } catch (RuntimeException error) {
            if (closed || requestId != overviewRequest || dataRequestId != overviewDataRequest) return;
            overviewStatus.setText("Dashboard unavailable: " + describe(error));
            overviewStatus.setStyle("-fx-text-fill: #a75434;");
        }
    }

    private void renderOverview(DashboardInfo data) {
        overviewValues.get("products").setText(Long.toString(data.inventory().totalProducts()));
        overviewValues.get("inventory-value").setText(money(data.inventory().purchaseCostInventoryValue()));
        overviewValues.get("sales-today").setText(money(data.sales().todaySales()));
        overviewValues.get("sales-month").setText(money(data.sales().monthlySales()));
        overviewValues.get("purchases-today").setText(money(data.purchases().todayAmount()));
        overviewValues.get("purchases-month").setText(money(data.purchases().monthlyAmount()));
        overviewValues.get("purchase-count").setText(Long.toString(data.purchases().invoiceCount()));
        overviewValues.get("pending-receipts").setText(Long.toString(data.purchases().pendingReceipts()));
        overviewValues.get("selling-potential").setText(money(data.inventory().sellingPricePotentialValue()));
        overviewValues.get("low-stock").setText(Long.toString(data.inventory().lowStockProducts()));
        overviewValues.get("out-of-stock").setText(Long.toString(data.inventory().outOfStockProducts()));
        overviewValues.get("missing-cost").setText(Long.toString(data.inventory().productsWithoutPurchaseCost()));
        overviewStatus.setText("Updated from authenticated shop records at "
            + java.time.LocalTime.now().withNano(0) + ".");
        overviewStatus.setStyle("");

        String costNote = data.inventory().productsWithoutPurchaseCost() == 0
                ? "All stocked products have recorded purchase cost."
                : data.inventory().productsWithoutPurchaseCost() + " stocked product(s) lack purchase cost; "
                        + "they are excluded from inventory valuation.";
        DashboardInfo.BusinessSummary summary = data.summary();
        overviewSummary.setText(costNote + " " + summary.salesInsight() + " " + summary.purchaseInsight()
                + " " + summary.bestSellerInsight());
        fillRows(recentActivity, data.recentTransactions().stream()
                .map(item -> item.type() + " · " + item.itemSummary() + " · " + money(item.amount())
                        + " · " + item.status()).toList(), "No recent transactions.");
        fillRows(alertList, data.alerts().stream()
                .map(alert -> alert.title() + " — " + alert.detail()).toList(), "No active business alerts.");
        fillRows(unitStock, data.inventory().stockByUnit().stream()
            .map(item -> item.quantity().toPlainString() + " " + item.unit()).toList(), "No inventory quantities.");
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
