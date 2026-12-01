package com.smartstock.desktop.billing;

import com.smartstock.desktop.ui.BillingView;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

public final class BillingPrototypeApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock - Billing Prototype");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1400, Math.max(800, bounds.getWidth() * 0.94));
        double height = Math.min(920, Math.max(560, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(900, width));
        stage.setMinHeight(Math.min(600, height));

        Scene scene = new Scene(new BillingView(), width, height);
        scene.getStylesheets().add(
                BillingPrototypeApplication.class
                        .getResource("/com/smartstock/desktop/application.css")
                        .toExternalForm());
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
