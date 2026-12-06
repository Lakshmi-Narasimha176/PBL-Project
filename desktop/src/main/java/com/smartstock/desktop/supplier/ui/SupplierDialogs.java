package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.model.Supplier;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.stage.Window;

final class SupplierDialogs {
    private SupplierDialogs() {
    }

    static boolean confirmDeactivation(Window owner, Supplier supplier) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Deactivate supplier");
        alert.setHeaderText("Deactivate " + supplier.companyName() + "?");
        alert.setContentText("This supplier will be marked inactive and retained in the supplier list. "
                + "Its purchase history will remain available.");
        SupplierStylesheets.applyTo(alert.getDialogPane());
        if (owner != null) {
            alert.initOwner(owner);
        }
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }

    static boolean confirmDeletion(Window owner, Supplier supplier) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        alert.setTitle("Delete supplier");
        alert.setHeaderText("Permanently remove " + supplier.companyName() + "?");
        alert.setContentText("This demo entry has no purchase history. Deletion cannot be undone.");
        SupplierStylesheets.applyTo(alert.getDialogPane());
        if (owner != null) {
            alert.initOwner(owner);
        }
        return alert.showAndWait().filter(ButtonType.OK::equals).isPresent();
    }
}
