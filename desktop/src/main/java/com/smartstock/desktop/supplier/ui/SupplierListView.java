package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import com.smartstock.desktop.supplier.service.SupplierService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.function.Consumer;
import java.util.function.Function;
import java.util.Locale;

public final class SupplierListView extends VBox {
    private final SupplierService supplierService;
    private final Consumer<Supplier> onView;
    private final Consumer<Supplier> onEdit;
    private final Consumer<Supplier> onDeactivate;
    private final Consumer<Supplier> onReactivate;
    private final Consumer<Supplier> onDelete;
    private final TextField searchField = new TextField();
    private final ComboBox<StatusFilter> statusFilter = new ComboBox<>();
    private final TableView<Supplier> table = new TableView<>();
    private final FilteredList<Supplier> filteredSuppliers;

    public SupplierListView(
            SupplierService supplierService,
            Consumer<Supplier> onView,
            Consumer<Supplier> onEdit,
            Consumer<Supplier> onDeactivate,
            Consumer<Supplier> onReactivate,
            Consumer<Supplier> onDelete) {
        this.supplierService = supplierService;
        this.onView = onView;
        this.onEdit = onEdit;
        this.onDeactivate = onDeactivate;
        this.onReactivate = onReactivate;
        this.onDelete = onDelete;
        getStyleClass().add("supplier-page-content");
        setSpacing(20);
        setPadding(new Insets(32, 36, 36, 36));
        filteredSuppliers = new FilteredList<>(supplierService.suppliers());

        Label eyebrow = new Label("SUPPLIER DIRECTORY");
        eyebrow.getStyleClass().add("supplier-eyebrow");
        Label heading = new Label("Suppliers");
        heading.getStyleClass().add("supplier-page-heading");
        Label description = new Label("Search, review, and manage your local supplier records.");
        description.getStyleClass().add("supplier-page-description");
        getChildren().addAll(new VBox(7, eyebrow, heading, description), createToolbar(), createTable());
    }

    public TableView<Supplier> table() {
        return table;
    }

    private HBox createToolbar() {
        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        searchField.setId("supplier-search");
        searchField.setPromptText("Search by company name");
        searchField.getStyleClass().add("supplier-search");
        searchField.textProperty().addListener((observable, previous, current) -> refreshFilter());
        HBox.setHgrow(searchField, Priority.ALWAYS);

        statusFilter.setId("supplier-status-filter");
        statusFilter.getStyleClass().add("supplier-filter");
        statusFilter.getItems().setAll(StatusFilter.values());
        statusFilter.setConverter(new StringConverter<>() {
            @Override
            public String toString(StatusFilter filter) {
                return filter == null ? "" : filter.label;
            }

            @Override
            public StatusFilter fromString(String value) {
                return StatusFilter.ALL;
            }
        });
        statusFilter.getSelectionModel().select(StatusFilter.ALL);
        statusFilter.valueProperty().addListener((observable, previous, current) -> refreshFilter());
        statusFilter.setPrefWidth(155);

        Label count = new Label();
        count.getStyleClass().add("supplier-result-count");
        filteredSuppliers.addListener((javafx.collections.ListChangeListener<Supplier>) change ->
                count.setText(filteredSuppliers.size() + " suppliers"));
        count.setText(filteredSuppliers.size() + " suppliers");
        toolbar.getChildren().addAll(searchField, statusFilter, count);
        return toolbar;
    }

    private TableView<Supplier> createTable() {
        table.setId("supplier-table");
        table.getStyleClass().add("supplier-table");
        table.setMinWidth(980);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No suppliers match your search."));

        TableColumn<Supplier, String> nameColumn = column("Supplier / Company", 1.55,
                Supplier::companyName);
        TableColumn<Supplier, String> statusColumn = new TableColumn<>("Status");
        statusColumn.setCellValueFactory(cell ->
                new ReadOnlyStringWrapper(cell.getValue().status().label()));
        statusColumn.setCellFactory(column -> new StatusCell());
        statusColumn.setPrefWidth(75);

        table.getColumns().setAll(
                column("Supplier ID", 0.78, Supplier::id),
                nameColumn,
                column("Contact Person", 1.0, Supplier::contactPerson),
                column("Phone", 0.95, Supplier::phoneNumber),
                column("Email", 1.35, Supplier::emailAddress),
                column("City", 0.75, Supplier::city),
                column("Products Supplied", 1.3, Supplier::productsSupplied),
                statusColumn,
                actionColumn());
        table.getSortOrder().setAll(nameColumn);

        SortedList<Supplier> sortedSuppliers = new SortedList<>(filteredSuppliers);
        sortedSuppliers.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sortedSuppliers);
        VBox.setVgrow(table, Priority.ALWAYS);
        return table;
    }

    private TableColumn<Supplier, Supplier> actionColumn() {
        TableColumn<Supplier, Supplier> actions = new TableColumn<>("Actions");
        actions.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue()));
        actions.setCellFactory(column -> new TableCell<Supplier, Supplier>() {
            private final Button view = actionButton("View", "supplier-row-secondary");
            private final Button edit = actionButton("Edit", "supplier-row-secondary");
            private final Button status = actionButton("Deactivate", "supplier-row-danger");
            private final Button delete = actionButton("Delete", "supplier-row-danger");
            private final HBox buttons = new HBox(5, view, edit, status, delete);

            {
                view.setOnAction(event -> onView.accept(getCurrentSupplier()));
                edit.setOnAction(event -> onEdit.accept(getCurrentSupplier()));
                status.setOnAction(event -> {
                    Supplier supplier = getCurrentSupplier();
                    if (supplier.status() == SupplierStatus.ACTIVE) {
                        onDeactivate.accept(supplier);
                    } else {
                        onReactivate.accept(supplier);
                    }
                });
                delete.setOnAction(event -> onDelete.accept(getCurrentSupplier()));
                buttons.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(Supplier supplier, boolean empty) {
                super.updateItem(supplier, empty);
                if (empty || supplier == null) {
                    setGraphic(null);
                    return;
                }
                status.setText(supplier.status() == SupplierStatus.ACTIVE ? "Deactivate" : "Reactivate");
                view.setId("supplier-view-" + supplier.id());
                edit.setId("supplier-edit-" + supplier.id());
                status.setId("supplier-status-" + supplier.id());
                delete.setId("supplier-delete-" + supplier.id());
                status.getStyleClass().removeAll("supplier-row-danger", "supplier-row-secondary");
                status.getStyleClass().add(supplier.status() == SupplierStatus.ACTIVE
                        ? "supplier-row-danger" : "supplier-row-secondary");
                boolean canDelete = supplierService.canDelete(supplier.id());
                delete.setDisable(!canDelete);
                delete.setTooltip(new Tooltip(canDelete
                        ? "Remove inactive test supplier"
                        : supplierService.isRemote()
                                ? "Supplier records are retained to preserve purchase history"
                                : "Only inactive suppliers without purchase history can be deleted"));
                setGraphic(buttons);
            }

            private Supplier getCurrentSupplier() {
                return getTableView().getItems().get(getIndex());
            }
        });
        actions.setPrefWidth(250);
        actions.setSortable(false);
        return actions;
    }

    private void refreshFilter() {
        String query = searchField.getText() == null ? "" : searchField.getText().trim();
        SupplierStatus selectedStatus = statusFilter.getValue() == null
                ? null : statusFilter.getValue().status;
        filteredSuppliers.setPredicate(supplier ->
                (query.isEmpty() || supplier.companyName().toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT)))
                        && (selectedStatus == null || supplier.status() == selectedStatus));
    }

    private static TableColumn<Supplier, String> column(
            String title,
            double widthWeight,
            Function<Supplier, String> value) {
        TableColumn<Supplier, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(92 * widthWeight);
        return column;
    }

    private static Button actionButton(String title, String styleClass) {
        Button button = new Button(title);
        button.getStyleClass().add(styleClass);
        return button;
    }

    private static final class StatusCell extends TableCell<Supplier, String> {
        @Override
        protected void updateItem(String status, boolean empty) {
            super.updateItem(status, empty);
            if (empty || status == null) {
                setText(null);
                setGraphic(null);
                return;
            }
            Label badge = new Label(status);
            badge.getStyleClass().add("supplier-status-pill");
            badge.getStyleClass().add("Active".equals(status)
                    ? "supplier-status-active" : "supplier-status-inactive");
            setGraphic(badge);
            setText(null);
        }
    }

    private enum StatusFilter {
        ALL("All statuses", null),
        ACTIVE("Active", SupplierStatus.ACTIVE),
        INACTIVE("Inactive", SupplierStatus.INACTIVE);

        private final String label;
        private final SupplierStatus status;

        StatusFilter(String label, SupplierStatus status) {
            this.label = label;
            this.status = status;
        }
    }
}
