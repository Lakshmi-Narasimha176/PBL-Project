package com.smartstock.desktop.notifications.ui;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.ui.AuthenticationView;
import com.smartstock.desktop.ui.DesktopScreen;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.net.http.HttpClient;
import java.time.Duration;

/** Standalone authenticated entry point retained for the Notifications workspace. */
public final class NotificationsCentreApplication extends Application {
    private BackendApiClient backendApi;
    private DesktopScreen activeScreen;
    private Scene scene;

    @Override
    public void start(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock — Notifications Centre");
        stage.setResizable(true);

        Rectangle2D bounds = Screen.getPrimary().getVisualBounds();
        double width = Math.min(1540, Math.max(1080, bounds.getWidth() * 0.94));
        double height = Math.min(960, Math.max(700, bounds.getHeight() * 0.90));
        stage.setMinWidth(Math.min(1080, width));
        stage.setMinHeight(Math.min(700, height));
        scene = new Scene(new StackPane(), width, height);
        scene.getStylesheets().add(NotificationsCentreApplication.class
                .getResource("/com/smartstock/desktop/application.css").toExternalForm());
        scene.getStylesheets().add(NotificationsCentreApplication.class
                .getResource("/com/smartstock/desktop/notifications/notifications.css").toExternalForm());
        scene.getStylesheets().add(NotificationsCentreApplication.class
                .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());

        ApplicationConfig config = ApplicationConfig.load();
        backendApi = new BackendApiClient(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), config);
        backendApi.setUnauthorizedHandler(() -> Platform.runLater(this::showAuthentication));
        stage.setOnCloseRequest(event -> closeActiveScreen());
        showAuthentication();
        stage.setScene(scene);
        stage.show();
        stage.centerOnScreen();
    }

    @Override
    public void stop() {
        closeActiveScreen();
        if (backendApi != null) backendApi.logout();
    }

    private void showAuthentication() {
        replaceScreen(new AuthenticationView(backendApi, profile ->
                replaceRoot(new NotificationsCentreView(backendApi, false))));
    }

    private void replaceScreen(DesktopScreen screen) {
        closeActiveScreen();
        activeScreen = screen;
        scene.setRoot(screen.root());
        activeScreen.start();
    }

    private void replaceRoot(Parent root) {
        closeActiveScreen();
        scene.setRoot(root);
    }

    private void closeActiveScreen() {
        if (activeScreen != null) {
            activeScreen.close();
            activeScreen = null;
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
