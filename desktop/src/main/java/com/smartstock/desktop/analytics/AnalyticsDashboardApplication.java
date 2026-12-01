package com.smartstock.desktop.analytics;

import com.smartstock.desktop.analytics.view.AnalyticsDashboardView;
import javafx.application.Application;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

public final class AnalyticsDashboardApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock - Analytics Prototype");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1540, Math.max(1000, bounds.getWidth() * 0.94));
        double height = Math.min(960, Math.max(640, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1000, width));
        stage.setMinHeight(Math.min(640, height));

        Scene scene = new Scene(new AnalyticsDashboardView(), width, height);
        scene.getStylesheets().add(
                AnalyticsDashboardApplication.class
                        .getResource("/com/smartstock/desktop/analytics/analytics.css")
                        .toExternalForm());
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
