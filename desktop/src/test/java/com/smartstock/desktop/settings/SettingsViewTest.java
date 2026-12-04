package com.smartstock.desktop.settings;

import com.smartstock.desktop.settings.model.ApplicationSettings;
import com.smartstock.desktop.settings.model.ApplicationSettings.AccentColour;
import com.smartstock.desktop.settings.model.ApplicationSettings.Currency;
import com.smartstock.desktop.settings.model.ApplicationSettings.DateFormat;
import com.smartstock.desktop.settings.model.ApplicationSettings.FontSize;
import com.smartstock.desktop.settings.model.ApplicationSettings.InventoryAlertDisplay;
import com.smartstock.desktop.settings.model.ApplicationSettings.PreferredLanguage;
import com.smartstock.desktop.settings.model.ApplicationSettings.StockDisplayUnit;
import com.smartstock.desktop.settings.model.ApplicationSettings.Theme;
import com.smartstock.desktop.settings.model.ApplicationSettings.TimeFormat;
import com.smartstock.desktop.settings.service.SettingsService;
import com.smartstock.desktop.settings.ui.SettingsView;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsViewTest {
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
    void rendersAndUpdatesSettingsProfileAndPrototypePreferences() throws Exception {
        runOnFxThread(() -> {
            SettingsService service = new SettingsService();
            SettingsView view = new SettingsView(service);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 1480, 960);
            scene.getStylesheets().add(SettingsView.class
                    .getResource("/com/smartstock/desktop/settings/settings.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            try {
                assertTrue(view.getStyleClass().contains("settings-theme-dark"));
                assertEquals("Green Basket Market",
                        ((TextField) findNode(view, "settings-profile-shopName")).getText());
                assertEquals("Address detection using Maps will be available when Location Intelligence is integrated.",
                        ((Label) findNode(view, "settings-location-placeholder")).getText());
                captureScreenshot(scene, Path.of("settings-screenshot.png"));
                captureScreenshot(scene, Path.of("settings-overview.png"));
                captureScreenshot(scene, Path.of("settings-shop-profile.png"));

                ((Button) findNode(view, "settings-profile-edit")).fire();
                TextField shopName = (TextField) findNode(view, "settings-profile-shopName");
                shopName.setText("");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("Shop name is required.",
                        ((Label) findNode(view, "settings-profile-error-shopName")).getText());
                assertEquals("Green Basket Market", service.profile().getShopName());

                shopName.setText("Northside Grocer");
                ((TextField) findNode(view, "settings-profile-phoneNumber")).setText("123");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("Enter a valid 10-digit Indian mobile number.",
                        ((Label) findNode(view, "settings-profile-error-phoneNumber")).getText());
                ((TextField) findNode(view, "settings-profile-phoneNumber")).setText("9876543210");
                ((TextField) findNode(view, "settings-profile-emailAddress")).setText("bad-email");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("Enter a valid email address.",
                        ((Label) findNode(view, "settings-profile-error-emailAddress")).getText());
                ((TextField) findNode(view, "settings-profile-emailAddress")).setText("shop@example.com");
                ((TextField) findNode(view, "settings-profile-pinCode")).setText("12345");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("Enter a valid 6-digit Indian PIN code.",
                        ((Label) findNode(view, "settings-profile-error-pinCode")).getText());
                ((TextField) findNode(view, "settings-profile-pinCode")).setText("411001");
                ((TextField) findNode(view, "settings-profile-city")).setText("");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("City is required.",
                        ((Label) findNode(view, "settings-profile-error-city")).getText());
                ((TextField) findNode(view, "settings-profile-city")).setText("Pune");
                ((TextField) findNode(view, "settings-profile-state")).setText("");
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("State is required.",
                        ((Label) findNode(view, "settings-profile-error-state")).getText());
                ((TextField) findNode(view, "settings-profile-state")).setText("Maharashtra");

                ((Button) findNode(view, "settings-nav-appearance")).fire();
                ((Button) findNode(view, "settings-nav-shop-profile")).fire();
                assertEquals("Northside Grocer",
                        ((TextField) findNode(view, "settings-profile-shopName")).getText());
                ((Button) findNode(view, "settings-profile-save")).fire();
                assertEquals("Northside Grocer", service.profile().getShopName());

                ((Button) findNode(view, "settings-profile-edit")).fire();
                shopName.setText("Discard This Name");
                ((Button) findNode(view, "settings-profile-cancel")).fire();
                assertEquals("Northside Grocer", shopName.getText());
                assertEquals("Northside Grocer", service.profile().getShopName());

                ((Button) findNode(view, "settings-nav-appearance")).fire();
                assertEquals("Appearance",
                        ((Label) findNode(view, "settings-page-heading-appearance")).getText());
                ((RadioButton) findNode(view, "settings-theme-light")).fire();
                assertEquals(Theme.LIGHT, service.settings().getTheme());
                assertTrue(view.getStyleClass().contains("settings-theme-light"));
                ((RadioButton) findNode(view, "settings-accent-blue")).fire();
                assertEquals(AccentColour.BLUE, service.settings().getAccentColour());
                assertTrue(view.getStyleClass().contains("settings-accent-blue"));
                ((RadioButton) findNode(view, "settings-font-large")).fire();
                assertEquals(FontSize.LARGE, service.settings().getFontSize());
                assertTrue(view.getStyleClass().contains("settings-font-large"));

                ((Button) findNode(view, "settings-nav-regional")).fire();
                select((ComboBox<?>) findNode(view, "settings-currency"), Currency.USD);
                select((ComboBox<?>) findNode(view, "settings-date-format"), DateFormat.YYYY_MM_DD);
                select((ComboBox<?>) findNode(view, "settings-time-format"), TimeFormat.TWELVE_HOUR);
                select((ComboBox<?>) findNode(view, "settings-language"), PreferredLanguage.HINDI);
                select((ComboBox<?>) findNode(view, "settings-regional-state"), "Karnataka");
                select((ComboBox<?>) findNode(view, "settings-regional-preference"), "South India");
                assertEquals(Currency.USD, service.settings().getCurrency());
                assertEquals(DateFormat.YYYY_MM_DD, service.settings().getDateFormat());
                assertEquals(TimeFormat.TWELVE_HOUR, service.settings().getTimeFormat());
                assertEquals(PreferredLanguage.HINDI, service.settings().getPreferredLanguage());
                assertEquals("Karnataka", service.settings().getRegionalState());
                assertEquals("South India", service.settings().getRegionalPreference());

                ((Button) findNode(view, "settings-nav-notifications")).fire();
                CheckBox lowStock = (CheckBox) findNode(view, "settings-notification-low-stock");
                lowStock.setSelected(false);
                ((CheckBox) findNode(view, "settings-notification-ai")).setSelected(true);
                assertFalse(service.settings().lowStockAlertsProperty().get());
                assertTrue(service.settings().aiProcurementRecommendationsProperty().get());
                assertEquals("DISABLED",
                        ((Label) findNode(view, "settings-notification-low-stock-state")).getText());
                ((Button) findNode(view, "settings-notification-restore")).fire();
                assertTrue(service.settings().lowStockAlertsProperty().get());
                assertFalse(service.settings().aiProcurementRecommendationsProperty().get());

                ((Button) findNode(view, "settings-nav-inventory")).fire();
                TextField threshold = (TextField) findNode(view, "settings-low-stock-threshold");
                threshold.setText("0");
                assertEquals(10, service.settings().getLowStockThreshold());
                assertTrue(((Label) findNode(view, "settings-low-stock-threshold-hint"))
                        .getText().contains("positive"));
                threshold.setText("22");
                assertEquals(22, service.settings().getLowStockThreshold());
                ((TextField) findNode(view, "settings-expiry-warning-days")).setText("14");
                assertEquals(14, service.settings().getExpiryWarningDays());
                select((ComboBox<?>) findNode(view, "settings-stock-display-unit"),
                        StockDisplayUnit.KILOGRAMS);
                select((ComboBox<?>) findNode(view, "settings-inventory-alert-display"),
                        InventoryAlertDisplay.CRITICAL_ONLY);
                assertEquals(StockDisplayUnit.KILOGRAMS, service.settings().getStockDisplayUnit());
                assertEquals(InventoryAlertDisplay.CRITICAL_ONLY,
                        service.settings().getInventoryAlertDisplay());

                ((Button) findNode(view, "settings-nav-about")).fire();
                assertNotNull(findNode(view, "settings-about-details"));
            } finally {
                stage.close();
            }
        });
    }

    @Test
    void capturesAppearanceAfterJavaFxRendersTheSelectedSection() throws Exception {
        CountDownLatch captured = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        runOnFxThread(() -> {
            SettingsView view = new SettingsView(new SettingsService());
            Stage stage = new Stage();
            Scene scene = new Scene(view, 1480, 960);
            scene.getStylesheets().add(SettingsView.class
                    .getResource("/com/smartstock/desktop/settings/settings.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            ((Button) findNode(view, "settings-nav-appearance")).fire();
            assertEquals("Appearance",
                    ((Label) findNode(view, "settings-page-heading-appearance")).getText());

            PauseTransition renderDelay = new PauseTransition(javafx.util.Duration.millis(120));
            renderDelay.setOnFinished(event -> {
                try {
                    captureScreenshot(scene, Path.of("settings-appearance.png"));
                } catch (Throwable exception) {
                    failure.set(exception);
                } finally {
                    stage.close();
                    captured.countDown();
                }
            });
            renderDelay.play();
        });
        assertTrue(captured.await(5, TimeUnit.SECONDS));
        if (failure.get() != null) {
            throw new AssertionError("Unable to capture the rendered Appearance section", failure.get());
        }
    }

    private static void select(ComboBox<?> combo, Object value) {
        combo.getSelectionModel().select(combo.getItems().indexOf(value));
        combo.fireEvent(new javafx.event.ActionEvent());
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
            ImageIO.write(image, "png", path.toFile());
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to write Settings screenshot", exception);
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
        assertTrue(done.await(15, TimeUnit.SECONDS));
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
