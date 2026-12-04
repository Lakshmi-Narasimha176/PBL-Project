package com.smartstock.desktop.supplier;

import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.ui.SupplierManagementView;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
            stage.setScene(scene);
            stage.show();
            stage.getScene().getRoot().applyCss();
            stage.getScene().getRoot().layout();

            try {
                assertTrue(view.getStyleClass().contains("supplier-app-shell"));
                assertNotNull(findNode(view, "supplier-add-button"));

                ButtonNode dashboardNav = findButton(view, "01     Dashboard");
                assertNotNull(dashboardNav);
                dashboardNav.button().fire();

                ButtonNode suppliersNav = findButton(view, "02     Suppliers");
                suppliersNav.button().fire();

                TableView<?> table = (TableView<?>) findNode(view, "supplier-table");
                assertNotNull(table);
                assertTrue(table.getItems().size() >= 5);

                TextField search = (TextField) findNode(view, "supplier-search");
                search.setText("Aarav");
                assertEquals(1, table.getItems().size());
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
        assertTrue(done.await(10, TimeUnit.SECONDS));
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
