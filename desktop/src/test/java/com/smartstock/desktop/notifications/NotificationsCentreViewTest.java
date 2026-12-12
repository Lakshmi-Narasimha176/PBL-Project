package com.smartstock.desktop.notifications.ui;

import com.smartstock.desktop.notifications.data.MockNotificationRepository;
import com.smartstock.desktop.notifications.service.NotificationService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationsCentreViewTest {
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
    void rendersDashboardFiltersDetailsAndInteractiveActions() throws Exception {
        runOnFxThread(() -> {
            NotificationService service = new NotificationService(new MockNotificationRepository());
            AtomicBoolean allowClear = new AtomicBoolean(false);
            NotificationsCentreView view = new NotificationsCentreView(service, allowClear::get);
            Stage stage = new Stage();
            Scene scene = new Scene(view, 1480, 960);
            scene.getStylesheets().add(NotificationsCentreView.class
                    .getResource("/com/smartstock/desktop/notifications/notifications.css").toExternalForm());
            scene.getStylesheets().add(NotificationsCentreView.class
                    .getResource("/com/smartstock/desktop/module-consistency.css").toExternalForm());
            stage.setScene(scene);
            stage.show();
            scene.getRoot().applyCss();
            scene.getRoot().layout();

            try {
                assertEquals("13", ((Label) findNode(view, "notifications-total")).getText());
                assertEquals("7", ((Label) findNode(view, "notifications-unread")).getText());
                assertNotNull(findNode(view, "notifications-detail-title"));
                assertNotNull(findNode(view, "notifications-detail-action"));
                captureScreenshot(scene, Path.of("target", "test-screenshots", "notifications-dashboard.png"));
                captureScreenshot(scene, Path.of("target", "test-screenshots", "notifications-details.png"));

                TextField search = (TextField) findNode(view, "notifications-search");
                search.setText("milk");
                assertEquals("1 item", ((Label) findNode(view, "notifications-result-count")).getText());

                search.clear();
                ComboBox<?> category = (ComboBox<?>) findNode(view, "notifications-category-filter");
                category.getSelectionModel().select(5);
                assertEquals("2 items", ((Label) findNode(view, "notifications-result-count")).getText());
                ComboBox<?> severity = (ComboBox<?>) findNode(view, "notifications-severity-filter");
                severity.getSelectionModel().select(3);
                assertEquals("2 items", ((Label) findNode(view, "notifications-result-count")).getText());
                ComboBox<?> readStatus = (ComboBox<?>) findNode(view, "notifications-read-filter");
                readStatus.getSelectionModel().select(1);
                assertEquals("1 item", ((Label) findNode(view, "notifications-result-count")).getText());
                readStatus.getSelectionModel().select(2);
                assertEquals("1 item", ((Label) findNode(view, "notifications-result-count")).getText());
                severity.getSelectionModel().select(1);
                assertEquals("0 items", ((Label) findNode(view, "notifications-result-count")).getText());
                assertNotNull(findNode(view, "notifications-empty-state"));

                category.getSelectionModel().select(0);
                severity.getSelectionModel().select(0);
                readStatus.getSelectionModel().select(0);
                Node secondCard = findNode(view, "notifications-card-demo-002");
                assertNotNull(secondCard);
                secondCard.fireEvent(new MouseEvent(MouseEvent.MOUSE_CLICKED,
                        1, 1, 1, 1, MouseButton.PRIMARY, 1,
                        false, false, false, false,
                        true, false, false,
                        false, false, true, null));
                assertEquals(service.notifications().stream()
                                .filter(notification -> notification.id().equals("demo-002"))
                                .findFirst().orElseThrow().title(),
                        ((Label) findNode(view, "notifications-detail-title")).getText());
                captureScreenshot(scene, Path.of("target", "test-screenshots", "notifications-details.png"));
                ((Button) findNode(view, "notification-mark-read-demo-001")).fire();
                assertEquals("6", ((Label) findNode(view, "notifications-unread")).getText());
                assertEquals("7", ((Label) findNode(view, "notifications-resolved")).getText());

                Button markAll = (Button) findNode(view, "notifications-mark-all-read");
                markAll.fire();
                assertEquals("0", ((Label) findNode(view, "notifications-unread")).getText());
                assertEquals("13", ((Label) findNode(view, "notifications-resolved")).getText());

                Button clearAll = (Button) findNode(view, "notifications-clear-all");
                clearAll.fire();
                assertEquals("13", ((Label) findNode(view, "notifications-total")).getText());
                allowClear.set(true);
                clearAll.fire();
                assertEquals("0", ((Label) findNode(view, "notifications-total")).getText());
                assertNotNull(findNode(view, "notifications-empty-state"));
                assertNotNull(findNode(view, "notifications-details-empty"));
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
            throw new IllegalStateException("Unable to write Notifications Centre screenshot", exception);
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
