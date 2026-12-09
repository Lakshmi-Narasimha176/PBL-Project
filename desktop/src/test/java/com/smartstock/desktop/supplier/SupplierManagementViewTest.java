package com.smartstock.desktop.supplier;

import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.ui.SupplierManagementView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupplierManagementViewTest {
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
        assertTrue(startup.await(5, TimeUnit.SECONDS));
    }

    @Test
    void standaloneViewRendersDashboardAndSupplierTable() throws Exception {
        runOnFxThread(() -> {
            SupplierService service = new SupplierService(new MockSupplierRepository());
            SupplierManagementView view = new SupplierManagementView(service);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 1400, 900);
            scene.getStylesheets().add(
                    SupplierManagementView.class
                            .getResource("/com/smartstock/desktop/application.css").toExternalForm());
            scene.getStylesheets().add(
                    SupplierManagementView.class
                            .getResource("/com/smartstock/desktop/supplier/supplier.css").toExternalForm());
            scene.getStylesheets().add(
                    SupplierManagementView.class
                            .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();

            try {
                assertTrue(view.getStyleClass().contains("supplier-app-shell"));
                assertNotNull(findNode(view, "supplier-add-button"));
                captureScreenshot(scene, Path.of("target", "test-screenshots", "supplier-dashboard.png"));

                ButtonNode dashboardNav = findButton(view, "01     Dashboard");
                assertNotNull(dashboardNav);
                dashboardNav.button().fire();

                ButtonNode suppliersNav = findButton(view, "02     Suppliers");
                suppliersNav.button().fire();
                scene.getRoot().applyCss();
                scene.getRoot().layout();
                captureScreenshot(scene, Path.of("target", "test-screenshots", "supplier-listing.png"));

                TableView<Supplier> table = (TableView<Supplier>) findNode(view, "supplier-table");
                assertNotNull(table);
                assertTrue(table.getItems().size() >= 5);

                TextField search = (TextField) findNode(view, "supplier-search");
                search.setText("Aarav");
                assertEquals(1, table.getItems().size());
                search.clear();
                ComboBox<?> statusFilter = (ComboBox<?>) findNode(view, "supplier-status-filter");
                statusFilter.getSelectionModel().select(1);
                assertTrue(table.getItems().stream()
                        .allMatch(supplier -> supplier.status()
                                == com.smartstock.desktop.supplier.model.SupplierStatus.ACTIVE));
                assertTrue(table.getItems().size() < service.suppliers().size());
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

    private record ButtonNode(javafx.scene.control.Button button) {
    }

    private static ButtonNode findButton(Parent parent, String text) {
        for (Node node : parent.getChildrenUnmodifiable()) {
            if (node instanceof javafx.scene.control.Button button
                    && text.equals(button.getText())) {
                return new ButtonNode(button);
            }
            if (node instanceof Parent nested) {
                ButtonNode found = findButton(nested, text);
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
        assertTrue(done.await(30, TimeUnit.SECONDS));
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

    private static void captureScreenshot(Scene scene, Path path) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        WritableImage snapshot = scene.getRoot().snapshot(null, null);
        PixelReader reader = snapshot.getPixelReader();
        int width = (int) snapshot.getWidth();
        int height = (int) snapshot.getHeight();
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        try {
            java.nio.file.Files.createDirectories(path.getParent());
            ImageIO.write(image, "png", path.toFile());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to write Supplier Management screenshot", exception);
        }
    }
}
