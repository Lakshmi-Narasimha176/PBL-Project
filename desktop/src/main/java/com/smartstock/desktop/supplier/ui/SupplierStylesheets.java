package com.smartstock.desktop.supplier.ui;

import javafx.scene.control.DialogPane;

import java.net.URL;
import java.util.Objects;

final class SupplierStylesheets {
    private static final String[] STYLESHEETS = {
            "/com/smartstock/desktop/application.css",
            "/com/smartstock/desktop/supplier/supplier.css",
            "/com/smartstock/desktop/module-consistency.css"
    };

    private SupplierStylesheets() {
    }

    static void applyTo(DialogPane dialogPane) {
        for (String stylesheet : STYLESHEETS) {
            URL resource = SupplierStylesheets.class.getResource(stylesheet);
            dialogPane.getStylesheets().add(
                    Objects.requireNonNull(resource, "Missing stylesheet: " + stylesheet).toExternalForm());
        }
    }
}
