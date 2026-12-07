package com.smartstock.desktop.settings.ui;

import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.application.Application;

public final class SettingsApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock - Settings Prototype");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1480, Math.max(1000, bounds.getWidth() * 0.94));
        double height = Math.min(940, Math.max(640, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1000, width));
        stage.setMinHeight(Math.min(640, height));

        Scene scene = new Scene(new SettingsView(), width, height);
        scene.getStylesheets().add(SettingsApplication.class
                .getResource("/com/smartstock/desktop/settings/settings.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
