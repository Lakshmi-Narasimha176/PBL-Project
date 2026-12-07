package com.smartstock.desktop;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.ui.AuthenticationView;
import com.smartstock.desktop.ui.DashboardView;
import com.smartstock.desktop.ui.DesktopScreen;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

import java.net.http.HttpClient;
import java.time.Duration;

public class SmartStockApplication extends Application {
    private BackendApiClient backendApi;
    private DesktopScreen activeScreen;
    private Scene scene;

    @Override
    public void start(Stage stage) {
        configureStage(stage);

        ApplicationConfig config = ApplicationConfig.load();
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .build();
        backendApi = new BackendApiClient(httpClient, config);
        backendApi.setUnauthorizedHandler(() -> Platform.runLater(this::showAuthentication));

        showAuthentication();
        stage.show();
        stage.centerOnScreen();
    }

    public void configureStage(Stage stage) {
        stage.initStyle(StageStyle.DECORATED);
        stage.setTitle("SmartStock — Retail Intelligence");
        stage.setResizable(true);

        Rectangle2D visualBounds = Screen.getPrimary().getVisualBounds();
        double windowWidth = Math.min(1240, Math.max(900, visualBounds.getWidth() * 0.92));
        double windowHeight = Math.min(740, Math.max(580, visualBounds.getHeight() * 0.90));

        stage.setMinWidth(Math.min(900, visualBounds.getWidth() * 0.75));
        stage.setMinHeight(Math.min(540, visualBounds.getHeight() * 0.75));

        scene = new Scene(new StackPane(), windowWidth, windowHeight);
        scene.getStylesheets().add(
                SmartStockApplication.class.getResource("/com/smartstock/desktop/application.css").toExternalForm());

        stage.setScene(scene);
        stage.setOnCloseRequest(event -> closeActiveScreen());
    }

    @Override
    public void stop() {
        closeActiveScreen();
        if (backendApi != null) {
            backendApi.logout();
        }
    }

    private void showAuthentication() {
        replaceScreen(new AuthenticationView(backendApi, this::showDashboard));
    }

    private void showDashboard(ShopProfile profile) {
        replaceScreen(new DashboardView(backendApi, profile, this::logout));
    }

    private void logout() {
        backendApi.logout();
        showAuthentication();
    }

    private void replaceScreen(DesktopScreen screen) {
        closeActiveScreen();
        activeScreen = screen;
        scene.setRoot(screen.root());
        activeScreen.start();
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
