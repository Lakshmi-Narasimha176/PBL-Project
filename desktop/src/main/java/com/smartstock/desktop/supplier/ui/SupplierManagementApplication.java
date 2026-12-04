package com.smartstock.desktop.supplier.ui;

import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

public final class SupplierManagementApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock - Supplier Management Prototype");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1480, Math.max(1000, bounds.getWidth() * 0.94));
        double height = Math.min(940, Math.max(640, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1000, width));
        stage.setMinHeight(Math.min(640, height));

        Scene scene = new Scene(new SupplierManagementView(), width, height);
        scene.getStylesheets().add(
                SupplierManagementApplication.class
                        .getResource("/com/smartstock/desktop/application.css").toExternalForm());
        scene.getStylesheets().add(
                SupplierManagementApplication.class
                        .getResource("/com/smartstock/desktop/supplier/supplier.css").toExternalForm());
        scene.getStylesheets().add(
                SupplierManagementApplication.class
                        .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
