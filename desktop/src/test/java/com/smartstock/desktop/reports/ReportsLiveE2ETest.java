package com.smartstock.desktop.reports;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ReportsInfo;
import com.smartstock.desktop.api.SaleRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import com.smartstock.desktop.reports.ui.ReportsView;
import com.smartstock.desktop.ui.DashboardView;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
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
import javafx.scene.control.TableView;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReportsLiveE2ETest {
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
    void showsLiveSalesReportValuesInDesktopInterface() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String identity = UUID.randomUUID().toString();
        BackendApiClient api = new BackendApiClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
        ShopProfile shop = api.register(new OwnerRegistrationRequest("Reports Test " + identity,
                "1 Reports Test Road", "Reports Test Owner",
                "desktop-reports-" + identity + "@example.test", PASSWORD, PASSWORD))
                .get(15, TimeUnit.SECONDS);
        var product = api.createProduct(new CreateProductRequest(
                "Report Item " + identity, "RP-" + identity.substring(0, 8),
                "Verification", "pcs", new BigDecimal("10.00"), new BigDecimal("20.00"),
                new BigDecimal("0.0000"), new BigDecimal("5.0000"))).get(15, TimeUnit.SECONDS);
        api.createSale(new SaleRequest(
                List.of(new SaleRequest.Item(product.id(), new BigDecimal("2.0000"), new BigDecimal("20.00"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH")).get(15, TimeUnit.SECONDS);

        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        ReportsInfo backendReport = api.reports(today.minusDays(29).atStartOfDay(ZoneOffset.UTC).toInstant(),
                today.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()).get(15, TimeUnit.SECONDS);
        ReportsInfo.Daily todaySales = backendReport.sales().byDay().stream()
                .filter(row -> today.equals(row.date())).findFirst().orElseThrow();
        assertEquals(new BigDecimal("40.0000"), todaySales.amount());
        assertEquals(1, todaySales.count());

        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<DashboardView> dashboardRef = new AtomicReference<>();
        runOnFxThread(() -> {
            Stage stage = new Stage();
            DashboardView dashboard = new DashboardView(api, shop, () -> { });
            stage.setScene(new Scene(dashboard, 1600, 1000));
            stage.show();
            dashboard.start();
            stageRef.set(stage);
            dashboardRef.set(dashboard);
        });
        DashboardView dashboard = dashboardRef.get();
        Stage stage = stageRef.get();
        runOnFxThread(() -> ((Button) requireNode(dashboard, "workspace-nav-reports")).fire());
        awaitFx(() -> findNode(dashboard, "reports-status") != null
                && labelText(dashboard, "reports-status").startsWith("Showing "));
        ReportsView reports = (ReportsView) requireNode(dashboard, "reports-root");
        TableView<ReportsInfo.Daily> daily = castTable(requireNode(reports, "reports-sales-daily-table"));
        ReportsInfo.Daily displayed = daily.getItems().stream()
                .filter(row -> today.equals(row.date())).findFirst().orElseThrow();
        assertEquals(todaySales.amount(), displayed.amount());
        assertEquals(todaySales.count(), displayed.count());
        assertEquals(1, daily.getItems().stream().mapToLong(ReportsInfo.Daily::count).sum());
        assertNotNull(findNode(reports, "reports-export-table"));
        assertNotNull(findNode(reports, "reports-print-button"));

        runOnFxThread(() -> {
            dashboard.close();
            stage.close();
            api.logout();
        });
    }

    @SuppressWarnings("unchecked")
    private static TableView<ReportsInfo.Daily> castTable(Node node) {
        return (TableView<ReportsInfo.Daily>) node;
    }

    private static String labelText(Parent root, String id) {
        Node node = requireNode(root, id);
        return node instanceof javafx.scene.control.Label label ? label.getText() : "";
    }

    private static Node requireNode(Parent root, String id) {
        Node node = findNode(root, id);
        if (node == null) throw new IllegalStateException("Could not find JavaFX node " + id);
        return node;
    }

    private static Node findNode(Parent parent, String id) {
        if (id.equals(parent.getId())) return parent;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) return child;
            if (child instanceof Parent nested) {
                Node found = findNode(nested, id);
                if (found != null) return found;
            }
        }
        return null;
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
