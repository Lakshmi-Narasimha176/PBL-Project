package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.BackendApiClient;
import com.smartstock.desktop.api.CreateProductRequest;
import com.smartstock.desktop.api.DashboardInfo;
import com.smartstock.desktop.api.OwnerRegistrationRequest;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SaleRequest;
import com.smartstock.desktop.api.ShopProfile;
import com.smartstock.desktop.config.ApplicationConfig;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.chart.LineChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class DashboardLiveE2ETest {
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
    void rendersLiveSalesAcrossSevenThirtyAndNinetyDayRanges() throws Exception {
        assumeTrue("true".equalsIgnoreCase(System.getenv("SMARTSTOCK_LIVE_E2E")),
                "Set SMARTSTOCK_LIVE_E2E=true to run against isolated MySQL.");
        String identity = UUID.randomUUID().toString();
        BackendApiClient client = new BackendApiClient(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build(), CONFIG);
        ShopProfile shop = client.register(new OwnerRegistrationRequest("Dashboard Test " + identity,
                "1 Dashboard Test Road", "Dashboard Test Owner",
                "desktop-dashboard-" + identity + "@example.test", PASSWORD, PASSWORD))
                .get(15, TimeUnit.SECONDS);
        ProductInfo product = client.createProduct(new CreateProductRequest(
                "Dashboard Item " + identity, "DH-" + identity.substring(0, 8),
                "Verification", "pcs", new BigDecimal("10.00"), new BigDecimal("20.00"),
                new BigDecimal("2.0000"), new BigDecimal("5.0000"))).get(15, TimeUnit.SECONDS);
        client.createSale(new SaleRequest(
                List.of(new SaleRequest.Item(product.id(), new BigDecimal("2.0000"), new BigDecimal("20.00"))),
                BigDecimal.ZERO, BigDecimal.ZERO, "CASH")).get(15, TimeUnit.SECONDS);

        AtomicInteger requestedDays = new AtomicInteger(7);
        BackendApi trackedApi = (BackendApi) Proxy.newProxyInstance(BackendApi.class.getClassLoader(),
                new Class<?>[] { BackendApi.class }, (proxy, method, args) -> {
                    if ("dashboard".equals(method.getName())) {
                        requestedDays.set((Integer) args[0]);
                    }
                    try {
                        return method.invoke(client, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
        AtomicReference<Stage> stageRef = new AtomicReference<>();
        AtomicReference<DashboardView> dashboardRef = new AtomicReference<>();
        runOnFxThread(() -> {
            Stage stage = new Stage();
            DashboardView dashboard = new DashboardView(trackedApi, shop, () -> { });
            stage.setScene(new Scene(dashboard, 1600, 1000));
            stage.show();
            dashboard.start();
            stageRef.set(stage);
            dashboardRef.set(dashboard);
        });
        DashboardView dashboard = dashboardRef.get();
        Stage stage = stageRef.get();
        DashboardInfo expected = client.dashboard(7).get(15, TimeUnit.SECONDS);
        awaitFx(() -> "Updated from your authenticated shop records."
                .equals(labelText(dashboard, "dashboard-status"))
                && hasLineChart(dashboard, "dashboard-sales-trend"));
        assertEquals(money(expected.sales().todaySales()), labelText(dashboard, "dashboard-value-sales-today"));
        assertChartContains(dashboard, "dashboard-sales-trend", new BigDecimal("40.0000"));

        for (int days : List.of(30, 90, 7)) {
            int selected = days;
            runOnFxThread(() -> ((ComboBox<Integer>) requireNode(dashboard, "dashboard-chart-range"))
                    .setValue(selected));
            awaitFx(() -> requestedDays.get() == selected
                    && "Updated from your authenticated shop records."
                            .equals(labelText(dashboard, "dashboard-status"))
                    && hasLineChart(dashboard, "dashboard-sales-trend"));
            DashboardInfo range = client.dashboard(days).get(15, TimeUnit.SECONDS);
            assertEquals(money(range.sales().todaySales()),
                    labelText(dashboard, "dashboard-value-sales-today"));
            assertChartContains(dashboard, "dashboard-sales-trend", new BigDecimal("40.0000"));
        }

        runOnFxThread(() -> {
            dashboard.close();
            stage.close();
            client.logout();
        });
    }

    private static void assertChartContains(Parent root, String id, BigDecimal amount) throws Exception {
        AtomicReference<Boolean> found = new AtomicReference<>(false);
        runOnFxThread(() -> {
            LineChart<?, ?> chart = (LineChart<?, ?>) requireNode(root, id);
            found.set(chart.getData().stream().flatMap(series -> series.getData().stream())
                    .anyMatch(point -> new BigDecimal(point.getYValue().toString()).compareTo(amount) == 0));
        });
        assertTrue(found.get(), "Expected the live sales value in " + id);
    }

    private static boolean hasLineChart(Parent root, String id) {
        Node node = findNode(root, id);
        return node instanceof LineChart<?, ?>;
    }

    private static String money(BigDecimal value) {
        return java.text.NumberFormat.getCurrencyInstance(new Locale("en", "IN")).format(value);
    }

    private static String labelText(Parent root, String id) {
        Node node = findNode(root, id);
        return node instanceof Label label ? label.getText() : "";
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
