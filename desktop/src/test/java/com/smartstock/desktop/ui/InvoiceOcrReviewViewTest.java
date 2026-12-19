package com.smartstock.desktop.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ProductInfo;
import com.smartstock.desktop.api.SupplierInfo;
import com.smartstock.desktop.purchases.InvoiceOcrExtraction;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class InvoiceOcrReviewViewTest {
    @BeforeAll
    static void startFx() throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        try { Platform.startup(() -> { Platform.setImplicitExit(false); started.countDown(); }); }
        catch (IllegalStateException alreadyStarted) { started.countDown(); }
        assertTrue(started.await(5, TimeUnit.SECONDS));
    }

    @Test
    void preselectsOnlyExactSupplierAndProductMatchesAndKeepsValuesEditable() throws Exception {
        SupplierInfo supplier = new SupplierInfo(3L, "ABC Foods", null, null, null, null, null, null, null,
                null, null, null, true, Instant.now());
        ProductInfo product = new ProductInfo(7L, "Rice", "RICE-01", "Grocery", "kg", BigDecimal.TEN,
                BigDecimal.valueOf(12), BigDecimal.ONE, true, BigDecimal.ZERO, false);
        InvoiceOcrExtraction extraction = new InvoiceOcrExtraction("ABC Foods", "INV-7",
                LocalDate.of(2026, 12, 10), List.of(new InvoiceOcrExtraction.Line("Rice", BigDecimal.valueOf(2),
                        new BigDecimal("10.50"), BigDecimal.ONE, new BigDecimal("5"), "kg", "LOT-A1",
                        LocalDate.of(2027, 12, 31))));
        FutureTask<Void> check = new FutureTask<>(() -> {
            InvoiceOcrReviewView view = new InvoiceOcrReviewView((BackendApi) java.lang.reflect.Proxy.newProxyInstance(
                    BackendApi.class.getClassLoader(), new Class<?>[] {BackendApi.class}, (proxy, method, args) -> null),
                    Path.of("invoice.png"), extraction, List.of(supplier), List.of(product), ignored -> { });
            @SuppressWarnings("unchecked")
            ComboBox<SupplierInfo> supplierField = (ComboBox<SupplierInfo>) find(view, "invoice-ocr-supplier");
            @SuppressWarnings("unchecked")
            ComboBox<ProductInfo> productField = (ComboBox<ProductInfo>) find(view, "invoice-ocr-product-1");
            assertSame(supplier, supplierField.getValue());
            assertSame(product, productField.getValue());
            assertEquals("INV-7", ((TextField) find(view, "invoice-ocr-number")).getText());
            assertEquals("2", ((TextField) find(view, "invoice-ocr-quantity-1")).getText());
            assertEquals("10.50", ((TextField) find(view, "invoice-ocr-unit-cost-1")).getText());
            assertEquals("LOT-A1", ((TextField) find(view, "invoice-ocr-batch-1")).getText());
            assertEquals(LocalDate.of(2027, 12, 31), ((javafx.scene.control.DatePicker) find(view, "invoice-ocr-expiry-1")).getValue());
            assertEquals("1", ((TextField) find(view, "invoice-ocr-discount-1")).getText());
            return null;
        });
        Platform.runLater(check);
        check.get(5, TimeUnit.SECONDS);
    }

    private static Node find(Parent parent, String id) {
        if (id.equals(parent.getId())) return parent;
        for (Node child : parent.getChildrenUnmodifiable()) {
            if (id.equals(child.getId())) return child;
            if (child instanceof Parent nested) {
                Node found = find(nested, id);
                if (found != null) return found;
            }
        }
        return null;
    }
}
