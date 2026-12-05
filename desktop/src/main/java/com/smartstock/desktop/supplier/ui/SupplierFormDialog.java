package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.service.SupplierService;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

final class SupplierFormDialog {
    private final SupplierService service;
    private final Supplier supplier;
    private final Map<String, TextField> fields = new LinkedHashMap<>();
    private final Map<String, Label> errors = new LinkedHashMap<>();
    private final ComboBox<String> paymentTerms = new ComboBox<>();
    private final TextArea notes = new TextArea();

    private SupplierFormDialog(SupplierService service, Supplier supplier) {
        this.service = service;
        this.supplier = supplier;
    }

    static Optional<SupplierDraft> open(Window owner, SupplierService service, Supplier supplier) {
        return new SupplierFormDialog(service, supplier).show(owner);
    }

    private Optional<SupplierDraft> show(Window owner) {
        boolean creating = supplier == null;
        Dialog<SupplierDraft> dialog = new Dialog<>();
        dialog.setTitle(creating ? "Add supplier" : "Edit supplier");
        dialog.setHeaderText(creating
                ? "Add a supplier to this in-memory prototype."
                : "Update supplier information. Existing purchase history is retained.");
        SupplierStylesheets.applyTo(dialog.getDialogPane());
        if (owner != null) {
            dialog.initOwner(owner);
        }

        ButtonType saveType = new ButtonType(
                creating ? "Save supplier" : "Save changes", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveType, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(createForm());
        dialog.getDialogPane().setPrefWidth(760);
        dialog.getDialogPane().setPrefHeight(700);
        dialog.setResultConverter(button -> button == saveType ? readDraft() : null);

        Node saveNode = dialog.getDialogPane().lookupButton(saveType);
        saveNode.addEventFilter(ActionEvent.ACTION, event -> {
            Map<String, String> validationErrors = service.validate(
                    readDraft(), supplier == null ? null : supplier.id());
            showErrors(validationErrors);
            if (!validationErrors.isEmpty()) {
                event.consume();
            }
        });
        return dialog.showAndWait();
    }

    private Node createForm() {
        VBox content = new VBox(16);
        content.setPadding(new Insets(8, 8, 18, 8));
        content.getChildren().addAll(
                sectionHeading("Company information"),
                fieldRow("Supplier / Company Name *", "companyName", supplierValue(Supplier::companyName)),
                fieldRow("Contact Person *", "contactPerson", supplierValue(Supplier::contactPerson)),
                fieldRow("Phone Number *", "phoneNumber", supplierValue(Supplier::phoneNumber)),
                fieldRow("Email Address *", "emailAddress", supplierValue(Supplier::emailAddress)),
                sectionHeading("Address information"),
                fieldRow("Full Address", "fullAddress", supplierValue(Supplier::fullAddress)),
                fieldRow("City *", "city", supplierValue(Supplier::city)),
                fieldRow("State *", "state", supplierValue(Supplier::state)),
                fieldRow("PIN Code *", "pinCode", supplierValue(Supplier::pinCode)),
                sectionHeading("Business information"),
                fieldRow("Products Supplied", "productsSupplied", supplierValue(Supplier::productsSupplied)),
                paymentTermsRow(),
                notesRow());
        javafx.scene.control.ScrollPane scrollPane = new javafx.scene.control.ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setPrefViewportHeight(560);
        return scrollPane;
    }

    private VBox fieldRow(String title, String key, String initialValue) {
        Label label = new Label(title);
        label.getStyleClass().add("supplier-form-label");
        TextField field = new TextField(initialValue);
        field.setId("supplier-field-" + key);
        field.getStyleClass().add("supplier-form-field");
        field.setPromptText(title.replace(" *", ""));
        Label error = errorLabel();
        field.textProperty().addListener((observable, previous, current) -> error.setText(""));
        fields.put(key, field);
        errors.put(key, error);
        VBox row = new VBox(5, label, field, error);
        row.getStyleClass().add("supplier-form-row");
        return row;
    }

    private VBox paymentTermsRow() {
        Label label = new Label("Payment Terms");
        label.getStyleClass().add("supplier-form-label");
        paymentTerms.getItems().setAll(
                "Immediate Payment", "7 Days", "15 Days", "30 Days", "45 Days");
        paymentTerms.setMaxWidth(Double.MAX_VALUE);
        paymentTerms.getStyleClass().add("supplier-form-field");
        paymentTerms.setValue(supplier == null ? "30 Days" : supplier.paymentTerms());
        VBox row = new VBox(5, label, paymentTerms);
        row.getStyleClass().add("supplier-form-row");
        return row;
    }

    private VBox notesRow() {
        Label label = new Label("Additional Notes");
        label.getStyleClass().add("supplier-form-label");
        notes.setId("supplier-field-additionalNotes");
        notes.setPromptText("Optional internal notes");
        notes.setWrapText(true);
        notes.setPrefRowCount(3);
        notes.setText(supplier == null ? "" : supplier.additionalNotes());
        notes.getStyleClass().add("supplier-form-field");
        VBox row = new VBox(5, label, notes);
        row.getStyleClass().add("supplier-form-row");
        return row;
    }

    private SupplierDraft readDraft() {
        return new SupplierDraft(
                value("companyName"),
                value("contactPerson"),
                value("phoneNumber"),
                value("emailAddress"),
                value("fullAddress"),
                value("city"),
                value("state"),
                value("pinCode"),
                value("productsSupplied"),
                paymentTerms.getValue() == null ? "" : paymentTerms.getValue(),
                notes.getText());
    }

    private void showErrors(Map<String, String> validationErrors) {
        errors.forEach((key, label) -> label.setText(validationErrors.getOrDefault(key, "")));
        fields.forEach((key, field) -> field.getStyleClass().remove("supplier-form-field-invalid"));
        validationErrors.keySet().stream().map(fields::get).filter(field -> field != null)
                .forEach(field -> field.getStyleClass().add("supplier-form-field-invalid"));
    }

    private String value(String key) {
        return fields.get(key).getText();
    }

    private String supplierValue(java.util.function.Function<Supplier, String> getter) {
        return supplier == null ? "" : getter.apply(supplier);
    }

    private static VBox sectionHeading(String text) {
        Label heading = new Label(text);
        heading.getStyleClass().add("supplier-form-section-heading");
        javafx.scene.layout.Region divider = new javafx.scene.layout.Region();
        divider.getStyleClass().add("supplier-form-divider");
        VBox section = new VBox(6, heading, divider);
        VBox.setVgrow(divider, Priority.NEVER);
        return section;
    }

    private static Label errorLabel() {
        Label label = new Label();
        label.getStyleClass().add("supplier-field-error");
        label.setWrapText(true);
        return label;
    }
}
