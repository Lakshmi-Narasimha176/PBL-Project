package com.smartstock.desktop.supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.supplier.model.SupplierStatus;
import com.smartstock.desktop.supplier.service.SupplierService;
import com.smartstock.desktop.supplier.ui.SupplierManagementView;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import javafx.geometry.Orientation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class SupplierLiveE2ETest {
    private static final String PASSWORD = "TestPass123!";
    private static final ApplicationConfig CONFIG =
            new ApplicationConfig(URI.create("http://127.0.0.1:8080"));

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
        assertTrue(startup.await(10, TimeUnit.SECONDS));
    }

    @Test
    void managesSupplierThroughDesktopUiAndBackend() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String email = "desktop-supplier-" + UUID.randomUUID() + "@example.test";
        BackendApiClient api = new BackendApiClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
        ShopProfile profile = api.register(new OwnerRegistrationRequest(
                "Desktop Supplier Test", "1 Supplier Test Road", "Desktop Supplier Owner",
                email, PASSWORD, PASSWORD)).get(15, TimeUnit.SECONDS);

        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<SupplierManagementView> viewRef = new AtomicReference<>();
        runOnFxThread(() -> {
            Stage stage = new Stage();
            SupplierManagementView view = new SupplierManagementView(new SupplierService(api), true);
            stage.setScene(new Scene(view, 1500, 900));
            stage.show();
            stageRef.set(stage);
            viewRef.set(view);
        });
        SupplierManagementView view = viewRef.get();
        Stage stage = stageRef.get();

        runOnFxThread(() -> {
            fillFormWhenOpened(Map.of(
                    "companyName", "Desktop Live Supplier",
                    "contactPerson", "Desktop Contact",
                    "phoneNumber", "9876543215",
                    "emailAddress", "desktop-supplier-record@example.test",
                    "fullAddress", "17 Desktop Supplier Street",
                    "city", "Pune",
                    "state", "Maharashtra",
                    "pinCode", "411002",
                    "productsSupplied", "Retail stock",
                    "additionalNotes", "JavaFX live verification"), "Save supplier");
            ((Button) requireNode(view, "supplier-add-button")).fire();
        });

        awaitFx(() -> view.supplierService().suppliers().stream()
                .anyMatch(supplier -> supplier.companyName().equals("Desktop Live Supplier")));
        var savedSupplier = view.supplierService().suppliers().stream()
                .filter(supplier -> supplier.companyName().equals("Desktop Live Supplier"))
                .findFirst().orElseThrow();
        assertEquals(SupplierStatus.ACTIVE, savedSupplier.status());
        assertEquals("desktop-supplier-record@example.test", savedSupplier.emailAddress());
        view.supplierService().details(savedSupplier.id()).get(10, TimeUnit.SECONDS);
        runOnFxThread(() -> {
            ((Button) requireNode(view, "supplier-nav-list")).fire();
            view.applyCss();
            view.layout();
            TableView<?> table = (TableView<?>) requireNode(view, "supplier-table");
            table.refresh();
            table.lookupAll(".scroll-bar").stream().filter(ScrollBar.class::isInstance)
                    .map(ScrollBar.class::cast)
                    .filter(scrollBar -> scrollBar.getOrientation() == Orientation.HORIZONTAL)
                    .forEach(scrollBar -> scrollBar.setValue(scrollBar.getMax()));
            table.layout();
        });
        String supplierId = savedSupplier.id();
        awaitFx(() -> view.lookup("#supplier-edit-" + supplierId) != null);

        runOnFxThread(() -> {
            fillFormWhenOpened(Map.of(
                    "companyName", "Desktop Live Supplier Updated",
                    "contactPerson", "Updated Desktop Contact",
                    "phoneNumber", "9876543215",
                    "emailAddress", "desktop-supplier-record@example.test",
                    "fullAddress", "17 Desktop Supplier Street",
                    "city", "Pune",
                    "state", "Maharashtra",
                    "pinCode", "411002",
                    "productsSupplied", "Retail stock",
                    "additionalNotes", "JavaFX edited verification"), "Save changes");
            ((Button) requireNode(view, "supplier-edit-" + supplierId)).fire();
        });
        awaitFx(() -> view.supplierService().findById(supplierId)
                .companyName().equals("Desktop Live Supplier Updated"));
        assertEquals("Updated Desktop Contact",
                view.supplierService().findById(supplierId).contactPerson());
        awaitFx(() -> view.lookup("#supplier-view-" + supplierId) != null);
        runOnFxThread(() -> {
            ((Button) requireNode(view, "supplier-view-" + supplierId)).fire();
        });
        awaitFx(() -> javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isShowing)
                .anyMatch(window -> window.getScene() != null
                        && window.getScene().getRoot().lookup("#supplier-purchase-history") != null));
        runOnFxThread(() -> javafx.stage.Window.getWindows().stream()
                .filter(javafx.stage.Window::isShowing)
                .filter(window -> window.getScene() != null
                        && window.getScene().getRoot().lookup("#supplier-purchase-history") != null)
                .findFirst().ifPresent(window -> window.getScene().getRoot().lookupAll(".button").stream()
                        .filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> "Close".equals(button.getText())).findFirst().orElseThrow().fire()));
        awaitFx(() -> view.lookup("#supplier-status-" + supplierId) != null);
        runOnFxThread(() -> {
            confirmWhenOpened();
            ((Button) requireNode(view, "supplier-status-" + supplierId)).fire();
        });
        awaitFx(() -> view.supplierService().findById(supplierId).status() == SupplierStatus.INACTIVE);
        awaitFx(() -> view.lookup("#supplier-status-" + supplierId) != null);
        runOnFxThread(() -> ((Button) requireNode(view, "supplier-status-" + supplierId)).fire());
        awaitFx(() -> view.supplierService().findById(supplierId).status() == SupplierStatus.ACTIVE);

        runOnFxThread(() -> {
            stage.close();
            api.logout();
        });
    }

    private static void fillFormWhenOpened(Map<String, String> fields, String saveButton) {
        Platform.runLater(() -> {
            for (var window : javafx.stage.Window.getWindows()) {
                if (!window.isShowing() || window.getScene() == null) continue;
                Parent root = window.getScene().getRoot();
                Node marker = root.lookup("#supplier-field-companyName");
                if (marker == null) continue;
                fields.forEach((key, value) -> {
                    Node field = root.lookup("#supplier-field-" + key);
                    if (field instanceof TextField textField) textField.setText(value);
                    else if (field instanceof TextArea textArea) textArea.setText(value);
                    else throw new IllegalStateException("Could not find form field " + key);
                });
                root.lookupAll(".button").stream()
                        .filter(Button.class::isInstance)
                        .map(Button.class::cast)
                        .filter(button -> saveButton.equals(button.getText()))
                        .findFirst().orElseThrow().fire();
                return;
            }
        });
    }

    private static void confirmWhenOpened() {
        Platform.runLater(() -> {
            for (var window : javafx.stage.Window.getWindows()) {
                if (!window.isShowing() || window.getScene() == null) continue;
                Node root = window.getScene().getRoot();
                if (root.lookup(".dialog-pane") == null) continue;
                root.lookupAll(".button").stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).filter(button -> "OK".equals(button.getText()))
                        .findFirst().ifPresent(Button::fire);
                return;
            }
        });
    }

    private static Node requireNode(Parent root, String id) {
        Node node = root.lookup("#" + id);
        if (node == null) throw new IllegalStateException("Could not find JavaFX node " + id);
        return node;
    }

    private static void awaitFx(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            AtomicReference<Boolean> result = new AtomicReference<>(false);
            runOnFxThread(() -> result.set(condition.getAsBoolean()));
            if (result.get()) return;
            Thread.sleep(50);
        }
        assertTrue(false, "Timed out waiting for JavaFX state.");
    }

    private static void runOnFxThread(Runnable action) throws Exception {
        if (Platform.isFxApplicationThread()) {
            action.run();
            return;
        }
        CountDownLatch complete = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Platform.runLater(() -> {
            try {
                action.run();
            } catch (Throwable error) {
                failure.set(error);
            } finally {
                complete.countDown();
            }
        });
        assertTrue(complete.await(10, TimeUnit.SECONDS), "JavaFX thread did not respond.");
        if (failure.get() != null) throw new AssertionError(failure.get());
    }
}
