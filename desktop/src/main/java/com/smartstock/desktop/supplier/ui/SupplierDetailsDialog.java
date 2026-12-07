package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.PurchaseRecord;
import com.smartstock.desktop.supplier.model.Supplier;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.geometry.Insets;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.math.BigDecimal;
import java.util.List;
import java.util.function.Function;

final class SupplierDetailsDialog {
    private SupplierDetailsDialog() {
    }

    static void open(Window owner, Supplier supplier) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.setTitle("Supplier details");
        dialog.setHeaderText(supplier.companyName() + "  ·  " + supplier.id());
        SupplierStylesheets.applyTo(dialog.getDialogPane());
        if (owner != null) {
            dialog.initOwner(owner);
        }
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.getDialogPane().setContent(createContent(supplier));
        dialog.getDialogPane().setPrefWidth(920);
        dialog.getDialogPane().setPrefHeight(700);
        dialog.showAndWait();
    }

    private static VBox createContent(Supplier supplier) {
        VBox content = new VBox(16);
        content.setPadding(new Insets(8, 8, 18, 8));

        Label informationTitle = new Label("Supplier information");
        informationTitle.getStyleClass().add("supplier-form-section-heading");
        GridPane information = new GridPane();
        information.getStyleClass().add("supplier-detail-grid");
        information.setHgap(20);
        information.setVgap(12);
        addDetail(information, 0, 0, "Supplier ID", supplier.id());
        addDetail(information, 1, 0, "Status", supplier.status().label());
        addDetail(information, 0, 1, "Company name", supplier.companyName());
        addDetail(information, 1, 1, "Contact person", supplier.contactPerson());
        addDetail(information, 0, 2, "Phone", supplier.phoneNumber());
        addDetail(information, 1, 2, "Email", supplier.emailAddress());
        addDetail(information, 0, 3, "Full address", supplier.fullAddress());
        addDetail(information, 1, 3, "City and state", supplier.city() + ", " + supplier.state()
                + " " + supplier.pinCode());
        addDetail(information, 0, 4, "Products supplied", supplier.productsSupplied());
        addDetail(information, 1, 4, "Payment terms", supplier.paymentTerms());
        addDetail(information, 0, 5, "Additional notes",
                supplier.additionalNotes().isBlank() ? "—" : supplier.additionalNotes());
        ColumnConstraints leftColumn = new ColumnConstraints();
        leftColumn.setPercentWidth(50);
        ColumnConstraints rightColumn = new ColumnConstraints();
        rightColumn.setPercentWidth(50);
        information.getColumnConstraints().setAll(leftColumn, rightColumn);

        Label historyTitle = new Label("Purchase history");
        historyTitle.getStyleClass().add("supplier-form-section-heading");
        Label historyCaption = new Label(
                "Showing the latest purchase-history page (up to 100 saved records). Partial payment balances are not stored.");
        historyCaption.getStyleClass().add("supplier-demo-note");
        historyCaption.setWrapText(true);
        TableView<PurchaseRecord> purchases = createPurchaseTable(supplier.purchaseHistory());

        BigDecimal totalValue = supplier.purchaseHistory().stream()
                .map(PurchaseRecord::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pendingValue = supplier.purchaseHistory().stream()
                .map(PurchaseRecord::outstandingAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        String lastPurchase = supplier.purchaseHistory().stream()
                .map(PurchaseRecord::purchaseDate).max(java.time.LocalDate::compareTo)
                .map(SupplierFormat::date).orElse("—");

        HBox metrics = new HBox(12,
                detailMetric("VALUE SHOWN", "INR " + SupplierFormat.money(totalValue)),
                detailMetric("PURCHASES SHOWN", Integer.toString(supplier.purchaseHistory().size())),
                detailMetric("LAST PURCHASE", lastPurchase),
                detailMetric("UNPAID (EXCL. PARTIAL)", "INR " + SupplierFormat.money(pendingValue)));
        metrics.getChildren().forEach(node -> HBox.setHgrow(node, Priority.ALWAYS));
        content.getChildren().addAll(informationTitle, information, historyTitle,
                historyCaption, purchases, metrics);
        return content;
    }

    private static TableView<PurchaseRecord> createPurchaseTable(List<PurchaseRecord> history) {
        TableView<PurchaseRecord> table = new TableView<>();
        table.setId("supplier-purchase-history");
        table.getStyleClass().add("supplier-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("No purchase history recorded for this supplier."));
        table.getColumns().setAll(
                column("Purchase reference", PurchaseRecord::reference, 1.0),
                column("Purchase date", purchase -> SupplierFormat.date(purchase.purchaseDate()), 1.0),
                column("Products", PurchaseRecord::products, 1.4),
                column("Quantity", purchase -> purchase.quantity().stripTrailingZeros().toPlainString(), 0.6),
                column("Amount", purchase -> "INR " + SupplierFormat.money(purchase.amount()), 0.9),
                column("Payment status", purchase -> purchase.paymentStatus().label(), 0.9));
        table.getItems().setAll(history);
        table.setPrefHeight(165);
        return table;
    }

    private static VBox detailMetric(String title, String value) {
        VBox card = new VBox(7);
        card.getStyleClass().add("supplier-detail-metric");
        Label heading = new Label(title);
        heading.getStyleClass().add("supplier-metric-title");
        Label amount = new Label(value);
        amount.getStyleClass().add("supplier-detail-metric-value");
        card.getChildren().addAll(heading, amount);
        return card;
    }

    private static void addDetail(GridPane grid, int column, int row, String title, String value) {
        VBox detail = new VBox(4);
        Label label = new Label(title.toUpperCase());
        label.getStyleClass().add("supplier-detail-label");
        Label content = new Label(value);
        content.getStyleClass().add("supplier-detail-value");
        content.setWrapText(true);
        detail.getChildren().addAll(label, content);
        grid.add(detail, column, row);
    }

    private static <T> TableColumn<PurchaseRecord, String> column(
            String title,
            Function<PurchaseRecord, String> value,
            double width) {
        TableColumn<PurchaseRecord, String> column = new TableColumn<>(title);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(value.apply(cell.getValue())));
        column.setPrefWidth(105 * width);
        return column;
    }
}
