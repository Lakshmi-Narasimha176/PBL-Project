package com.smartstock.desktop.analytics;

import com.smartstock.desktop.analytics.model.DateRange;
import com.smartstock.desktop.analytics.view.AnalyticsDashboardView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AnalyticsDashboardViewTest {
    @BeforeAll
    static void initializeJavaFx() throws Exception {
        CountDownLatch startup = new CountDownLatch(1);
        try {
            Platform.startup(() -> {
                Platform.setImplicitExit(false);
                startup.countDown();
            });
        } catch (IllegalStateException alreadyStarted) {
            Platform.setImplicitExit(false);
            startup.countDown();
        }
        assertTrue(startup.await(5, TimeUnit.SECONDS), "JavaFX toolkit initialization timed out");
    }

    @Test
    void standaloneLauncherLoadsTheAnalyticsSceneAndStylesheet() throws Exception {
        runOnFxThread(() -> {
            Stage stage = new Stage();
            try {
                new AnalyticsDashboardApplication().start(stage);

                assertTrue(stage.isShowing());
                assertEquals("SmartStock - Analytics Prototype", stage.getTitle());
                assertTrue(stage.getScene().getRoot() instanceof AnalyticsDashboardView);
                assertTrue(stage.getScene().getStylesheets().stream()
                        .anyMatch(stylesheet -> stylesheet.contains("analytics.css")));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void rendersChartsAndUpdatesDataForDateAndProductFilters() throws Exception {
        runOnFxThread(() -> {
            AnalyticsDashboardView view = new AnalyticsDashboardView();
            Stage stage = new Stage();
            stage.setScene(new Scene(view, 1200, 800));
            stage.show();
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();

            try {
                var salesChart = (LineChart<String, Number>) findNode(view, "sales-trend-chart");
                TableView<?> profitTable = (TableView<?>) findNode(view, "profit-table");
                assertNotNull(salesChart);
                assertNotNull(profitTable);
                assertNotNull(findNode(view, "movement-section"));
                assertNotNull(findNode(view, "valuation-section"));
                assertNotNull(findNode(view, "risk-table"));
                assertEquals(2, salesChart.getData().size());
                assertTrue(salesChart.getData().get(0).getData().size() > 0);

                ComboBox<?> rangeFilter = (ComboBox<?>) findNode(view, "date-range-filter");
                rangeFilter.getSelectionModel().select(rangeFilter.getItems().indexOf(DateRange.DAYS_7));
                assertEquals(7, salesChart.getData().get(0).getData().size());

                var search = (javafx.scene.control.TextField) findNode(view, "product-search");
                search.setText("SKU-001");
                assertEquals(1, profitTable.getItems().size());
                profitTable.getSelectionModel().select(0);
                assertTrue(((javafx.scene.control.Label) findNode(view, "selected-product-detail"))
                        .getText().contains("SKU-001"));
                assertTrue(view.getStyleClass().contains("analytics-root"));
            } finally {
                stage.close();
            }
        });
    }

    private static Node findNode(Parent parent, String id) {
        if (id.equals(parent.getId())) {
            return parent;
        }
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) {
                return child;
            }
            if (child instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable exception) {
                failure.set(exception);
            } finally {
                done.countDown();
            }
        });
        assertTrue(done.await(10, TimeUnit.SECONDS), "JavaFX test action timed out");
        if (failure.get() != null) {
            if (failure.get() instanceof Exception exception) {
                throw exception;
            }
            if (failure.get() instanceof Error error) {
                throw error;
            }
            throw new RuntimeException(failure.get());
        }
    }
}
