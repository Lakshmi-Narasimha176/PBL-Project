package com.smartstock.desktop.ui.component;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.HealthStatus;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.shape.Circle;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;

import java.util.concurrent.atomic.AtomicBoolean;

public final class BackendConnectionIndicator extends HBox implements AutoCloseable {
    private final BackendApi backendApi;
    private final Circle indicator = new Circle(4);
    private final Label statusLabel = new Label("Checking backend");
    private final Tooltip tooltip = new Tooltip("Checking backend connection");
    private final AtomicBoolean requestPending = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private final Timeline refreshTimer;

    public BackendConnectionIndicator(BackendApi backendApi) {
        this.backendApi = backendApi;
        getStyleClass().add("connection-indicator");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(9);
        indicator.getStyleClass().add("connection-dot");
        statusLabel.getStyleClass().add("connection-label");
        getChildren().addAll(indicator, statusLabel);
        Tooltip.install(this, tooltip);
        refreshTimer = new Timeline(new KeyFrame(Duration.seconds(15), event -> refresh()));
        refreshTimer.setCycleCount(Timeline.INDEFINITE);
    }

    public void start() {
        refresh();
        refreshTimer.play();
    }

    @Override
    public void close() {
        closed.set(true);
        refreshTimer.stop();
    }

    private void refresh() {
        if (closed.get() || !requestPending.compareAndSet(false, true)) {
            return;
        }
        backendApi.checkHealth().whenComplete((status, error) -> {
            requestPending.set(false);
            if (closed.get()) {
                return;
            }
            HealthStatus result = error == null
                    ? status
                    : HealthStatus.disconnected("Health check failed: " + error.getMessage());
            Platform.runLater(() -> {
                if (!closed.get()) {
                    showStatus(result);
                }
            });
        });
    }

    private void showStatus(HealthStatus status) {
        statusLabel.setText(status.available() ? "Backend connected" : "Backend disconnected");
        indicator.getStyleClass().removeAll("connection-dot-online", "connection-dot-offline");
        indicator.getStyleClass().add(status.available() ? "connection-dot-online" : "connection-dot-offline");
        tooltip.setText(status.message());
        getStyleClass().removeAll("connection-online", "connection-offline");
        getStyleClass().add(status.available() ? "connection-online" : "connection-offline");
    }
}
