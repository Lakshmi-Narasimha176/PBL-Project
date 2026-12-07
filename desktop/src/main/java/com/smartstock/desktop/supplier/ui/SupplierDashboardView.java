package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierStatistics;
import com.smartstock.desktop.supplier.service.SupplierService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.TilePane;
import javafx.scene.layout.VBox;

import java.time.format.DateTimeFormatter;
import java.util.List;

public final class SupplierDashboardView extends VBox {
    public SupplierDashboardView(SupplierService service, Runnable onAddSupplier, Runnable onViewSuppliers) {
        getStyleClass().add("supplier-page-content");
        setSpacing(22);
        setPadding(new Insets(32, 36, 36, 36));

        Label eyebrow = new Label("SUPPLIER OPERATIONS");
        eyebrow.getStyleClass().add("supplier-eyebrow");
        Label heading = new Label("Supplier dashboard");
        heading.getStyleClass().add("supplier-page-heading");
        Label description = new Label("A clear view of your supplier relationships and purchase activity.");
        description.getStyleClass().add("supplier-page-description");
        VBox intro = new VBox(7, eyebrow, heading, description);

        Button addButton = new Button("+  Add a supplier");
        addButton.getStyleClass().add("supplier-primary-button");
        addButton.setOnAction(event -> onAddSupplier.run());
        Button viewButton = new Button("View suppliers");
        viewButton.getStyleClass().add("supplier-secondary-button");
        viewButton.setOnAction(event -> onViewSuppliers.run());
        HBox header = new HBox(16, intro, new HBox(9, viewButton, addButton));
        header.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(intro, Priority.ALWAYS);

        SupplierStatistics statistics = service.statistics();
        TilePane cards = new TilePane();
        cards.getStyleClass().add("supplier-summary-grid");
        cards.setHgap(14);
        cards.setVgap(14);
        cards.setPrefColumns(4);
        cards.setPrefTileWidth(190);
        cards.setPrefTileHeight(135);
        cards.getChildren().addAll(
                metric("TOTAL SUPPLIERS", statistics.totalSuppliers(), "Across all statuses", "navy"),
                metric("ACTIVE SUPPLIERS", statistics.activeSuppliers(), "Ready to supply", "green"),
                metric("INACTIVE SUPPLIERS", statistics.inactiveSuppliers(), "Retained on file", "amber"),
                metric("PENDING PAYMENTS", service.isRemote() ? "—" : Integer.toString(statistics.suppliersWithPendingPayments()),
                        service.isRemote() ? "Payment balances are not stored" : "Suppliers with unpaid demo purchases", "rose"));

        HBox lowerContent = new HBox(18, createRecentSuppliers(service), createStatistics(service, statistics));
        lowerContent.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(lowerContent.getChildren().get(0), Priority.ALWAYS);
        HBox.setHgrow(lowerContent.getChildren().get(1), Priority.ALWAYS);
        getChildren().addAll(header, cards, lowerContent);
    }

    private VBox createRecentSuppliers(SupplierService service) {
        VBox card = sectionCard("Recently added suppliers",
                "The newest entries in your local supplier list.");
        TableView<Supplier> table = new TableView<>();
        table.setId("recent-suppliers-table");
        table.getStyleClass().add("supplier-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No suppliers have been added."));
        table.getColumns().setAll(
                textColumn("Supplier", supplier -> supplier.companyName(), 1.5),
                textColumn("City", Supplier::city, 0.8),
                textColumn("Added", supplier -> supplier.addedDate()
                        .format(DateTimeFormatter.ofPattern("dd MMM yyyy")), 0.9),
                textColumn("Status", supplier -> supplier.status().label(), 0.7));
        List<Supplier> recent = service.recentlyAdded(5);
        table.getItems().setAll(recent);
        table.setPrefHeight(250);
        VBox.setVgrow(table, Priority.ALWAYS);
        card.getChildren().add(table);
        return card;
    }

    private VBox createStatistics(SupplierService service, SupplierStatistics statistics) {
        VBox card = sectionCard("Supplier statistics", service.isRemote()
                ? "Open a supplier to review its saved, paginated purchase history."
                : "Supplier purchase and payment totals.");
        if (service.isRemote()) {
            statLine(card, "Purchase summary", "See supplier history");
            statLine(card, "Partial payment balance", "Not recorded");
        } else {
            statLine(card, "Mock purchase records", Integer.toString(statistics.totalPurchases()));
            statLine(card, "Total purchase value", "INR " + SupplierFormat.money(statistics.totalPurchaseValue()));
            statLine(card, "Pending payment value", "INR " + SupplierFormat.money(statistics.pendingPaymentAmount()));
        }
        statLine(card, "Active share", service.suppliers().isEmpty()
                ? "0%" : Math.round(statistics.activeSuppliers() * 100.0 / statistics.totalSuppliers()) + "%");
        Label note = new Label(service.isRemote()
                ? "Partial payment balances are not stored by the backend."
                : "All figures are local test data.");
        note.getStyleClass().add("supplier-demo-note");
        note.setWrapText(true);
        card.getChildren().add(note);
        return card;
    }

    private static VBox metric(String title, int value, String caption, String accent) {
        return metric(title, Integer.toString(value), caption, accent);
    }

    private static VBox metric(String title, String value, String caption, String accent) {
        VBox card = new VBox(12);
        card.getStyleClass().addAll("supplier-metric-card", "supplier-metric-" + accent);
        Label heading = new Label(title);
        heading.getStyleClass().add("supplier-metric-title");
        Label amount = new Label(value);
        amount.getStyleClass().add("supplier-metric-value");
        Label detail = new Label(caption);
        detail.getStyleClass().add("supplier-metric-caption");
        detail.setWrapText(true);
        card.getChildren().addAll(heading, amount, detail);
        return card;
    }

    private static VBox sectionCard(String title, String subtitle) {
        VBox card = new VBox(14);
        card.getStyleClass().add("supplier-panel");
        Label heading = new Label(title);
        heading.getStyleClass().add("supplier-panel-heading");
        Label description = new Label(subtitle);
        description.getStyleClass().add("supplier-panel-description");
        card.getChildren().addAll(heading, description);
        return card;
    }

    private static void statLine(VBox card, String title, String value) {
        HBox row = new HBox(8);
        row.getStyleClass().add("supplier-stat-row");
        Label label = new Label(title);
        label.getStyleClass().add("supplier-stat-label");
        Label amount = new Label(value);
        amount.getStyleClass().add("supplier-stat-value");
        HBox.setHgrow(label, Priority.ALWAYS);
        row.getChildren().addAll(label, amount);
        card.getChildren().add(row);
    }

    private static TableColumn<Supplier, String> textColumn(
            String title,
            java.util.function.Function<Supplier, String> value,
            double width) {
        TableColumn<Supplier, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(95 * width);
        return column;
    }
}
