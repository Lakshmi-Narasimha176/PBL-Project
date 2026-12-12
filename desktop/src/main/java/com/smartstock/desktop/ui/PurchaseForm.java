package com.smartstock.desktop.ui;

import com.fasterxml.jackson.databind.JsonNode;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SupplierInfo;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.StringConverter;

/** Create or edit a draft purchase. The backend calculates every total. */
class PurchaseForm extends VBox {
    private record Line(long productId, String name, BigDecimal quantity, BigDecimal unitCost,
            BigDecimal discount, BigDecimal tax) {
        @Override
        public String toString() {
            return name + " × " + quantity + " @ ₹" + unitCost + " (discount " + discount + ", tax " + tax + "%)";
        }
    }

    PurchaseForm(JsonNode old, List<SupplierInfo> suppliers, List<ProductInfo> products,
            Consumer<Map<String, Object>> save) {
        super(8);
        ComboBox<SupplierInfo> supplier = new ComboBox<>();
        supplier.getItems().setAll(suppliers.stream().filter(SupplierInfo::active).toList());
        supplier.setConverter(names(SupplierInfo::name));
        supplier.setPromptText("Supplier");
        ComboBox<ProductInfo> product = new ComboBox<>();
        product.getItems().setAll(products.stream().filter(ProductInfo::active).toList());
        product.setConverter(names(ProductInfo::name));
        product.setPromptText("Product");

        LocalDate originalDay = old == null ? LocalDate.now()
                : Instant.parse(old.path("purchasedAt").asText()).atZone(ZoneId.systemDefault()).toLocalDate();
        DatePicker purchased = new DatePicker(originalDay);
        DatePicker invoiceDate = new DatePicker();
        TextField invoice = field("Invoice number", "");
        TextField method = field("Payment method", "");
        TextField notes = field("Notes", "");
        TextField charges = field("Additional charges", "0");
        ComboBox<String> payment = new ComboBox<>();
        payment.getItems().addAll("UNPAID", "PARTIAL", "PAID");
        payment.setValue("UNPAID");
        ListView<Line> lines = new ListView<>();
        lines.setPrefHeight(140);

        if (old != null) {
            supplier.getItems().stream().filter(s -> s.id() == old.path("supplierId").asLong())
                    .findFirst().ifPresent(supplier::setValue);
            invoice.setText(text(old, "invoiceNumber"));
            method.setText(text(old, "paymentMethod"));
            notes.setText(text(old, "notes"));
            charges.setText(old.path("additionalCharges").asText("0"));
            payment.setValue(old.path("paymentStatus").asText());
            if (!text(old, "invoiceDate").isEmpty()) {
                invoiceDate.setValue(LocalDate.parse(text(old, "invoiceDate")));
            }
            for (JsonNode i : old.path("items")) {
                lines.getItems().add(new Line(i.path("productId").asLong(), i.path("productName").asText(),
                        new BigDecimal(i.path("quantity").asText()), new BigDecimal(i.path("unitCost").asText()),
                        new BigDecimal(i.path("discountAmount").asText()), new BigDecimal(i.path("taxRate").asText())));
            }
        }

        TextField quantity = field("Quantity", "");
        TextField cost = field("Unit cost", "");
        TextField discount = field("Line discount", "0");
        TextField tax = field("Tax %", "0");
        Label error = new Label();
        Button add = new Button("Add line");
        add.setOnAction(e -> {
            try {
                ProductInfo chosen = product.getValue();
                BigDecimal q = number(quantity);
                BigDecimal c = number(cost);
                BigDecimal d = number(discount);
                BigDecimal t = number(tax);
                if (chosen == null || q.signum() <= 0 || c.signum() < 0 || d.signum() < 0 || t.signum() < 0) {
                    error.setText("Choose a product, a quantity above zero and non-negative amounts.");
                    return;
                }
                lines.getItems().add(new Line(chosen.id(), chosen.name(), q, c, d, t));
                error.setText("");
            } catch (NumberFormatException ex) {
                error.setText("Enter valid numbers.");
            }
        });
        Button remove = new Button("Remove selected line");
        remove.setOnAction(e -> {
            int index = lines.getSelectionModel().getSelectedIndex();
            if (index >= 0) {
                lines.getItems().remove(index);
            }
        });
        Button submit = new Button(old == null ? "Create draft" : "Save changes");
        submit.setOnAction(e -> {
            if (supplier.getValue() == null || purchased.getValue() == null || lines.getItems().isEmpty()) {
                error.setText("Choose a supplier and date, and add at least one line.");
                return;
            }
            Map<String, Object> body = new LinkedHashMap<>();
            try {
                body.put("additionalCharges", number(charges));
            } catch (NumberFormatException ex) {
                error.setText("Enter valid additional charges.");
                return;
            }
            body.put("supplierId", supplier.getValue().id());
            body.put("purchasedAt", old != null && purchased.getValue().equals(originalDay)
                    ? old.path("purchasedAt").asText()
                    : purchased.getValue().atStartOfDay(ZoneId.systemDefault()).toInstant().toString());
            body.put("invoiceNumber", invoice.getText().trim());
            body.put("invoiceDate", invoiceDate.getValue() == null ? null : invoiceDate.getValue().toString());
            body.put("paymentStatus", payment.getValue());
            body.put("paymentMethod", method.getText().trim());
            body.put("notes", notes.getText().trim());
            body.put("items", lines.getItems().stream().map(l -> Map.of("productId", l.productId(),
                    "quantity", l.quantity(), "unitCost", l.unitCost(),
                    "discountAmount", l.discount(), "taxRate", l.tax())).toList());
            save.accept(body);
        });
        getChildren().addAll(supplier, new HBox(8, new Label("Purchased"), purchased,
                new Label("Invoice date"), invoiceDate), new HBox(8, invoice, payment, method), notes, charges,
                new HBox(8, product, quantity, cost, discount, tax, add), lines, remove, error, submit);
    }

    private static String text(JsonNode node, String name) {
        return node.hasNonNull(name) ? node.get(name).asText() : "";
    }

    private static TextField field(String prompt, String value) {
        TextField field = new TextField(value);
        field.setPromptText(prompt);
        return field;
    }

    private static BigDecimal number(TextField field) {
        return new BigDecimal(field.getText().trim());
    }

    private static <T> StringConverter<T> names(java.util.function.Function<T, String> name) {
        return new StringConverter<>() {
            @Override
            public String toString(T value) {
                return value == null ? "" : name.apply(value);
            }

            @Override
            public T fromString(String ignored) {
                return null;
            }
        };
    }
}
