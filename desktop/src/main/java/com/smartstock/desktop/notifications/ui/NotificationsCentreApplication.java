package com.smartstock.desktop.notifications.ui;

import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.application.Application;

public final class NotificationsCentreApplication extends Application {
    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock - Notifications Centre Prototype");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1540, Math.max(1080, bounds.getWidth() * 0.94));
        double height = Math.min(960, Math.max(700, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1080, width));
        stage.setMinHeight(Math.min(700, height));

        Scene scene = new Scene(new NotificationsCentreView(), width, height);
        scene.getStylesheets().add(NotificationsCentreApplication.class
                .getResource("/com/smartstock/desktop/notifications/notifications.css").toExternalForm());
        scene.getStylesheets().add(NotificationsCentreApplication.class
                .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
