package com.smartstock.desktop.ui;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.notifications.ui.NotificationsCentreView;
import com.smartstock.desktop.reports.ui.ReportsView;
import com.smartstock.desktop.settings.ui.SettingsView;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.ui.SupplierManagementView;
import com.smartstock.desktop.ui.component.BackendConnectionIndicator;
import com.smartstock.desktop.ui.component.NavigationButton;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.net.URL;
import java.util.ArrayList;
import java.util.List;

public final class DashboardView extends BorderPane implements DesktopScreen {
    private final BackendConnectionIndicator connectionIndicator;
    private final BackendApi backendApi;
    private final ShopProfile profile;
    private final Runnable onLogout;
    private final VBox pageContent = new VBox(26);
    private final List<NavigationButton> navigationButtons = new ArrayList<>();
    private final Label workspaceTitle = new Label("SMARTSTOCK  /  WORKSPACE");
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
        pageContent.getChildren().clear();
        pageContent.setPadding(new Insets(38, 42, 48, 42));

        Label eyebrow = new Label("YOUR BUSINESS, AT A GLANCE");
        eyebrow.getStyleClass().add("eyebrow");
        Label heading = new Label("Good to see you.");
        heading.getStyleClass().add("page-heading");
        Label description = new Label("Your retail workspace is ready to connect to SmartStock services.");
        description.getStyleClass().add("page-description");

        VBox intro = new VBox(9, eyebrow, heading, description);
        TilePane metrics = new TilePane();
        metrics.getStyleClass().add("metric-grid");
        metrics.setHgap(16);
        metrics.setVgap(16);
        metrics.setPrefColumns(3);
        metrics.setPrefTileWidth(220);
        metrics.setPrefTileHeight(142);
        metrics.getChildren().addAll(
                createMetricCard("PRODUCTS", "Inventory overview"),
                createMetricCard("SALES TODAY", "Daily performance"),
                createMetricCard("LOW STOCK", "Replenishment watch"));

        HBox setupCard = createSetupCard();
        pageContent.getChildren().addAll(intro, metrics, setupCard);
    }

    private VBox createMetricCard(String label, String detail) {
        VBox card = new VBox(16);
        card.getStyleClass().add("metric-card");
        Label title = new Label(label);
        title.getStyleClass().add("metric-title");
        Label value = new Label("--");
        value.getStyleClass().add("metric-value");
        Label caption = new Label(detail);
        caption.getStyleClass().add("metric-caption");
        card.getChildren().addAll(title, value, caption);
        return card;
    }

    private HBox createSetupCard() {
        HBox card = new HBox(18);
        card.getStyleClass().add("setup-card");
        card.setAlignment(Pos.CENTER_LEFT);
        Label accent = new Label("01");
        accent.getStyleClass().add("setup-number");

        VBox copy = new VBox(7);
        Label title = new Label("Your dashboard foundation is in place");
        title.getStyleClass().add("setup-title");
        Label detail = new Label(
                "Inventory and business insights will appear here as the backend workflows become available.");
        detail.getStyleClass().add("setup-description");
        detail.setWrapText(true);
        copy.getChildren().addAll(title, detail);
        HBox.setHgrow(copy, Priority.ALWAYS);
        card.getChildren().addAll(accent, copy);
        return card;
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
