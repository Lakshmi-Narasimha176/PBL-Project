package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.ui.AuthenticationView;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import java.net.http.HttpClient;
import java.time.Duration;

public final class SupplierManagementApplication extends Application {
    private BackendApiClient api;
    private Scene scene;

    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock — Supplier Management");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1480, Math.max(1000, bounds.getWidth() * 0.94));
        double height = Math.min(940, Math.max(640, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1000, width));
        stage.setMinHeight(Math.min(640, height));

        api = new BackendApiClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(),
                ApplicationConfig.load());
        scene = new Scene(new AuthenticationView(api, profile -> showSuppliers()), width, height);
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
        api.setUnauthorizedHandler(() -> Platform.runLater(this::showAuthentication));
    }

    private void showSuppliers() {
        scene.setRoot(new SupplierManagementView(new SupplierService(api), false));
    }

    private void showAuthentication() {
        scene.setRoot(new AuthenticationView(api, profile -> showSuppliers()));
    }

    @Override
    public void stop() {
        if (api != null) api.logout();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
