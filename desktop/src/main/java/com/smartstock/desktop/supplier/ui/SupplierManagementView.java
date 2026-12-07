package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.service.SupplierService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import javafx.application.Platform;
import java.util.concurrent.CompletionException;

public final class SupplierManagementView extends BorderPane {
    private final SupplierService supplierService;
    private final StackPane pageHost = new StackPane();
    private final Button dashboardNavigation = navigationButton("01", "Dashboard");
    private final Button suppliersNavigation = navigationButton("02", "Suppliers");
    private final Label operationStatus = new Label();
    private final Button refreshButton = new Button("Refresh");
    private boolean showingSuppliers;

    public SupplierManagementView(SupplierService supplierService) {
        this(supplierService, false);
    }

    public SupplierManagementView(SupplierService supplierService, boolean embedded) {
        this.supplierService = supplierService;
        getStyleClass().addAll("supplier-app-shell", embedded ? "supplier-embedded" : "supplier-standalone");
        if (!embedded) {
            setLeft(createSidebar());
        }
        setCenter(createWorkspace());
        showDashboard();
        refreshButton.setOnAction(event -> refreshData());
        refreshData();
    }

    public SupplierService supplierService() {
        return supplierService;
    }

    private VBox createSidebar() {
        VBox sidebar = new VBox(28);
        sidebar.getStyleClass().add("supplier-sidebar");
        sidebar.setPrefWidth(244);
        sidebar.setMinWidth(220);

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Label mark = new Label("S");
        mark.getStyleClass().add("supplier-brand-mark");
        VBox brandCopy = new VBox(3);
        Label name = new Label("SmartStock");
        name.getStyleClass().add("supplier-brand-name");
        Label descriptor = new Label("SUPPLIER WORKSPACE");
        descriptor.getStyleClass().add("supplier-brand-caption");
        brandCopy.getChildren().addAll(name, descriptor);
        brand.getChildren().addAll(mark, brandCopy);

        Label section = new Label("MANAGEMENT");
        section.getStyleClass().add("supplier-sidebar-caption");
        VBox navigation = new VBox(7, dashboardNavigation, suppliersNavigation);
        dashboardNavigation.setOnAction(event -> showDashboard());
        suppliersNavigation.setOnAction(event -> showSuppliers());
        dashboardNavigation.setId("supplier-nav-dashboard");
        suppliersNavigation.setId("supplier-nav-list");

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        Label prototypeNote = new Label("LOCAL PROTOTYPE\nIllustrative data only");
        prototypeNote.getStyleClass().add("supplier-sidebar-note");
        sidebar.getChildren().addAll(brand, section, navigation, spacer, prototypeNote);
        return sidebar;
    }

    private BorderPane createWorkspace() {
        BorderPane workspace = new BorderPane();
        workspace.getStyleClass().add("supplier-workspace");
        workspace.setTop(createTopBar());

        ScrollPane scrollPane = new ScrollPane(pageHost);
        scrollPane.getStyleClass().add("supplier-scroll");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        workspace.setCenter(scrollPane);
        return workspace;
    }

    private HBox createTopBar() {
        HBox topBar = new HBox(12);
        topBar.getStyleClass().add("supplier-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(0, 34, 0, 36));

        Label breadcrumb = new Label("SMARTSTOCK  /  SUPPLIER MANAGEMENT");
        breadcrumb.getStyleClass().add("supplier-top-caption");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        operationStatus.getStyleClass().add("supplier-top-caption");
        Button addButton = new Button("+  Add supplier");
        addButton.getStyleClass().add("supplier-primary-button");
        addButton.setId("supplier-add-button");
        addButton.setOnAction(event -> openSupplierForm(null));
        if (getStyleClass().contains("supplier-embedded")) {
            Button overviewButton = new Button("Dashboard");
            overviewButton.setId("supplier-nav-dashboard");
            overviewButton.getStyleClass().add("supplier-secondary-button");
            overviewButton.setOnAction(event -> showDashboard());
            Button suppliersButton = new Button("Suppliers");
            suppliersButton.setId("supplier-nav-list");
            suppliersButton.getStyleClass().add("supplier-secondary-button");
            suppliersButton.setOnAction(event -> showSuppliers());
            HBox sectionNavigation = new HBox(7, overviewButton, suppliersButton);
            sectionNavigation.setAlignment(Pos.CENTER_LEFT);
            topBar.getChildren().addAll(breadcrumb, sectionNavigation, spacer, operationStatus, refreshButton, addButton);
        } else {
            topBar.getChildren().addAll(breadcrumb, spacer, operationStatus, refreshButton, addButton);
        }
        return topBar;
    }

    private void showDashboard() {
        showingSuppliers = false;
        selectNavigation(dashboardNavigation);
        SupplierDashboardView dashboard = new SupplierDashboardView(supplierService,
                () -> openSupplierForm(null), this::showSuppliers);
        showPage(dashboard);
    }

    private void showSuppliers() {
        showingSuppliers = true;
        selectNavigation(suppliersNavigation);
        SupplierListView list = new SupplierListView(
                supplierService,
                this::showSupplierDetails,
                this::openSupplierForm,
                this::confirmDeactivation,
                this::reactivateSupplier,
                this::confirmDeletion);
        showPage(list);
    }

    private void showPage(Node page) {
        pageHost.getChildren().setAll(page);
    }

    private void selectNavigation(Button selected) {
        dashboardNavigation.getStyleClass().remove("supplier-nav-selected");
        suppliersNavigation.getStyleClass().remove("supplier-nav-selected");
        selected.getStyleClass().add("supplier-nav-selected");
    }

    private void openSupplierForm(Supplier supplier) {
        Window owner = getScene() == null ? null : getScene().getWindow();
        SupplierFormDialog.open(owner, supplierService, supplier).ifPresent(draft -> {
            if (supplierService.isRemote()) {
                operationStatus.setText("Saving supplier…");
                var future = supplier == null ? supplierService.createRemote(draft)
                        : supplierService.editRemote(supplier.id(), draft);
                future.whenComplete((saved, failure) -> Platform.runLater(() -> {
                    if (failure != null) showError(failure); else { operationStatus.setText("Supplier saved"); refreshData(); }
                }));
            } else if (supplier == null) {
                supplierService.create(draft); showSuppliers();
            } else {
                supplierService.edit(supplier.id(), draft); showSuppliers();
            }
        });
    }

    private void showSupplierDetails(Supplier supplier) {
        Window owner = getScene() == null ? null : getScene().getWindow();
        if (supplierService.isRemote()) {
            operationStatus.setText("Loading supplier history…");
            supplierService.details(supplier.id()).whenComplete((details, failure) -> Platform.runLater(() -> {
                if (failure != null) showError(failure);
                else { operationStatus.setText(""); SupplierDetailsDialog.open(owner, details); }
            }));
        } else SupplierDetailsDialog.open(owner, supplier);
    }

    private void confirmDeactivation(Supplier supplier) {
        if (SupplierDialogs.confirmDeactivation(getScene().getWindow(), supplier)) {
            if (supplierService.isRemote()) changeStatus(supplier, false);
            else supplierService.deactivate(supplier.id(), true);
        }
    }

    private void reactivateSupplier(Supplier supplier) {
        if (supplierService.isRemote()) changeStatus(supplier, true); else supplierService.reactivate(supplier.id());
    }

    private void confirmDeletion(Supplier supplier) {
        if (SupplierDialogs.confirmDeletion(getScene().getWindow(), supplier)
                && supplierService.canDelete(supplier.id())) {
            supplierService.delete(supplier.id(), true);
        }
    }

    private void changeStatus(Supplier supplier, boolean active) {
        operationStatus.setText("Updating supplier…");
        supplierService.setActiveRemote(supplier.id(), active).whenComplete((updated, failure) -> Platform.runLater(() -> {
            if (failure != null) showError(failure); else { operationStatus.setText("Status updated"); refreshData(); }
        }));
    }

    private void refreshData() {
        if (!supplierService.isRemote()) return;
        refreshButton.setDisable(true);
        operationStatus.setText("Loading suppliers…");
        supplierService.refresh().whenComplete((items, failure) -> Platform.runLater(() -> {
            refreshButton.setDisable(false);
            if (failure != null) showError(failure);
            else { operationStatus.setText(items.isEmpty() ? "No supplier records" : "Supplier data refreshed");
                if (showingSuppliers) showSuppliers(); else showDashboard(); }
        }));
    }

    private void showError(Throwable error) {
        Throwable cause = error;
        while (cause instanceof CompletionException && cause.getCause() != null) cause = cause.getCause();
        operationStatus.setText(cause.getMessage() == null ? "Supplier request failed" : cause.getMessage());
    }

    private static Button navigationButton(String number, String title) {
        Button button = new Button(number + "     " + title);
        button.getStyleClass().add("supplier-nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        return button;
    }
}
