package com.smartstock.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SmartStockApplicationTest {

    @BeforeAll
    static void initJavaFx() throws Exception {
        CountDownLatch startupLatch = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                startupLatch.countDown();
            });
        } catch (IllegalStateException ignored) {
            Platform.setImplicitExit(false);
            startupLatch.countDown();
        }
        assertTrue(startupLatch.await(5, TimeUnit.SECONDS), "JavaFX toolkit initialization timed out");
    }

    @Test
    void configureStageSetsNativeDecorationsAndTitle() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                Stage stage = new Stage();
                SmartStockApplication app = new SmartStockApplication();
                app.configureStage(stage);

                assertEquals(StageStyle.DECORATED, stage.getStyle(), "Stage must use StageStyle.DECORATED");
                assertEquals("SmartStock — Retail Intelligence", stage.getTitle(), "Stage title must match specification");
                assertTrue(stage.isResizable(), "Stage must be resizable");
                assertNotNull(stage.getScene(), "Stage scene must be initialized");
                assertTrue(stage.getMinWidth() >= 600, "Min width must accommodate content");
                assertTrue(stage.getMinHeight() >= 400, "Min height must accommodate content");
                assertTrue(stage.getScene().getWidth() >= stage.getMinWidth(), "Scene width must be within bounds");
                assertTrue(stage.getScene().getHeight() >= stage.getMinHeight(), "Scene height must be within bounds");

                stage.show();
                stage.centerOnScreen();

                assertTrue(stage.isShowing(), "Stage should be visible");
                assertTrue(stage.getX() >= 0, "Window X must be within screen bounds (not negative/offscreen): " + stage.getX());
                assertTrue(stage.getY() >= 0, "Window Y must be within screen bounds (not negative/offscreen): " + stage.getY());

                stage.close();
            } finally {
                latch.countDown();
            }
        });
        assertTrue(latch.await(5, TimeUnit.SECONDS), "Stage configuration timed out");
    }
}
