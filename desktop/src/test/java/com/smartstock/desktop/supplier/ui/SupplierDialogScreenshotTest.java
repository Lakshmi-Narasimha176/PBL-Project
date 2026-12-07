package com.smartstock.desktop.supplier.ui;

import com.smartstock.desktop.supplier.data.MockSupplierRepository;
import com.smartstock.desktop.supplier.model.Supplier;
import com.smartstock.desktop.supplier.model.SupplierDraft;
import com.smartstock.desktop.supplier.service.SupplierService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.DialogPane;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SupplierDialogScreenshotTest {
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
    void capturesAddSupplierFormAndSupplierDetails() throws Exception {
        runOnFxThread(() -> {
            SupplierService service = new SupplierService(new MockSupplierRepository(List.of()));
            Stage owner = new Stage();
            owner.setScene(new Scene(new SupplierManagementView(service), 1400, 900));
            owner.getScene().getStylesheets().add(SupplierDialogScreenshotTest.class
                    .getResource("/com/smartstock/desktop/application.css").toExternalForm());
            owner.getScene().getStylesheets().add(SupplierDialogScreenshotTest.class
                    .getResource("/com/smartstock/desktop/supplier/supplier.css").toExternalForm());
            owner.getScene().getStylesheets().add(SupplierDialogScreenshotTest.class
                    .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());
            owner.show();

            try {
                AtomicReference<Throwable> dialogFailure = new AtomicReference<>();
                Platform.runLater(() -> {
                    try {
                        DialogPane dialogPane = activeDialogPane();
                        assertNotNull(dialogPane);
                        setField(dialogPane, "companyName", "Coastal Fresh Foods");
                        setField(dialogPane, "contactPerson", "Mira Patel");
                        setField(dialogPane, "phoneNumber", "9876543210");
                        setField(dialogPane, "emailAddress", "mira@coastalfresh.example");
                        setField(dialogPane, "fullAddress", "18 Harbour Road");
                        setField(dialogPane, "city", "Mumbai");
                        setField(dialogPane, "state", "Maharashtra");
                        setField(dialogPane, "pinCode", "400001");
                        setField(dialogPane, "productsSupplied", "Fresh produce");
                        captureScreenshot(dialogPane.getScene(), Path.of("target", "test-screenshots", "supplier-add-form.png"));
                        findButton(dialogPane, "Save supplier").fire();
                    } catch (Throwable exception) {
                        dialogFailure.set(exception);
                    }
                });
                SupplierDraft draft = SupplierFormDialog.open(owner, service, null).orElseThrow();
                if (dialogFailure.get() != null) {
                    throw new IllegalStateException("Could not capture supplier form", dialogFailure.get());
                }
                Supplier supplier = service.create(draft);

                Platform.runLater(() -> {
                    try {
                        DialogPane dialogPane = activeDialogPane();
                        assertNotNull(dialogPane);
                        captureScreenshot(dialogPane.getScene(), Path.of("target", "test-screenshots", "supplier-details.png"));
                        findButton(dialogPane, "Close").fire();
                    } catch (Throwable exception) {
                        dialogFailure.set(exception);
                    }
                });
                SupplierDetailsDialog.open(owner, supplier);
                if (dialogFailure.get() != null) {
                    throw new IllegalStateException("Could not capture supplier details", dialogFailure.get());
                }
            } finally {
                owner.close();
            }
        });
    }

    private static DialogPane activeDialogPane() {
        return Window.getWindows().stream()
                .filter(Window::isShowing)
                .map(Window::getScene)
                .filter(scene -> scene != null && scene.getRoot() instanceof DialogPane)
                .map(scene -> (DialogPane) scene.getRoot())
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Supplier dialog was not shown"));
    }

    private static void setField(DialogPane dialogPane, String key, String value) {
        Node field = dialogPane.lookup("#supplier-field-" + key);
        if (!(field instanceof TextField textField)) {
            throw new IllegalStateException("Supplier form field not found: " + key);
        }
        textField.setText(value);
    }

    private static Button findButton(DialogPane dialogPane, String title) {
        return dialogPane.lookupAll(".button").stream()
                .filter(Button.class::isInstance)
                .map(Button.class::cast)
                .filter(button -> title.equals(button.getText()))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Dialog button not found: " + title));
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
            throw new IllegalStateException("Unable to write supplier dialog screenshot", exception);
        }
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
        assertTrue(done.await(20, TimeUnit.SECONDS));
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
