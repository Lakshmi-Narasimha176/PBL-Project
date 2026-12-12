package com.smartstock.purchases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.entities.InventoryBatch;
import com.smartstock.entities.Product;
import com.smartstock.entities.Shop;
import com.smartstock.entities.ShopOwner;
import com.smartstock.entities.StockMovement;
import com.smartstock.entities.StockMovementType;
import com.smartstock.entities.Supplier;
import com.smartstock.notifications.ExpiryNotificationScheduler;
import com.smartstock.notifications.NotificationService;
import com.smartstock.repositories.InventoryBatchRepository;
import com.smartstock.repositories.InvoiceDocumentRepository;
import com.smartstock.repositories.NotificationRepository;
import com.smartstock.repositories.ProductRepository;
import com.smartstock.repositories.PurchaseItemRepository;
import com.smartstock.repositories.PurchaseRepository;
import com.smartstock.repositories.SaleRepository;
import com.smartstock.repositories.ShopOwnerRepository;
import com.smartstock.repositories.ShopRepository;
import com.smartstock.repositories.StockMovementRepository;
import com.smartstock.repositories.SupplierRepository;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "SMARTSTOCK_MYSQL_INTEGRATION", matches = "true")
@ActiveProfiles("mysql-test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK)
@AutoConfigureMockMvc
class PurchaseMySqlIntegrationTest {
    private static final Path INVOICE_TEST_STORAGE = Path.of("target", "invoice-integration-test").toAbsolutePath();
    private static final String INVOICE_TEST_KEY = java.util.Base64.getEncoder().encodeToString(new byte[32]);

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
        registry.add("smartstock.invoice.storage-directory", () -> INVOICE_TEST_STORAGE.toString());
        registry.add("smartstock.invoice.encryption-key", () -> INVOICE_TEST_KEY);
    }

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @Autowired ObjectMapper objectMapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired ShopRepository shops;
    @Autowired ShopOwnerRepository owners;
    @Autowired ProductRepository products;
    @Autowired SupplierRepository suppliers;
    @Autowired PurchaseRepository purchases;
    @Autowired PurchaseItemRepository purchaseItems;
    @Autowired InvoiceDocumentRepository invoiceDocuments;
    @Autowired SaleRepository sales;
    @Autowired StockMovementRepository movements;
    @Autowired InventoryBatchRepository batches;
    @Autowired NotificationRepository notificationRepository;
    @Autowired NotificationService notifications;
    @Autowired ExpiryNotificationScheduler expiryNotifications;
    @Autowired PurchaseService purchaseService;

    private Shop shop;
    private Shop otherShop;
    private ShopOwner owner;
    private ShopOwner otherOwner;
    private Product rice;
    private Product foreignProduct;
    private Supplier supplier;
    private Supplier foreignSupplier;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        shop = shops.save(new Shop("Purchase integration " + suffix, "Test"));
        otherShop = shops.save(new Shop("Foreign integration " + suffix, "Test"));
        owner = owners.saveAndFlush(new ShopOwner(shop, "Owner " + suffix,
                "owner-" + suffix + "@example.test", "not-used"));
        otherOwner = owners.saveAndFlush(new ShopOwner(otherShop, "Foreign " + suffix,
                "foreign-" + suffix + "@example.test", "not-used"));
        rice = products.save(new Product(shop, "Rice " + suffix, "RICE-" + suffix, "Food", "kg",
                new BigDecimal("2.0000"), new BigDecimal("5.0000"), new BigDecimal("5.0000")));
        foreignProduct = products.save(new Product(otherShop, "Foreign product " + suffix, "FOREIGN-" + suffix,
                "Food", "kg", new BigDecimal("2.0000"), new BigDecimal("5.0000"), new BigDecimal("5.0000")));
        supplier = suppliers.save(new Supplier(shop, "Supplier " + suffix));
        foreignSupplier = suppliers.save(new Supplier(otherShop, "Foreign supplier " + suffix));
        movements.save(new StockMovement(shop, rice, StockMovementType.OPENING,
                BigDecimal.ZERO, rice.getUnit(), null, null, "Integration opening"));
        movements.save(new StockMovement(otherShop, foreignProduct, StockMovementType.OPENING,
                new BigDecimal("10.0000"), foreignProduct.getUnit(), null, null, "Integration opening"));
    }

    @Test
    void purchaseAndSalesApisMatchPersistedRowsAndKeepAllRecordsShopScoped() throws Exception {
        String ownerToken = token(owner, shop);
        String foreignToken = token(otherOwner, otherShop);
        String purchaseBody = """
                {
                  "supplierId": %d,
                  "purchasedAt": "2026-12-11T00:00:00Z",
                  "invoiceNumber": "INV-%s",
                  "invoiceDate": "2026-12-11",
                  "paymentStatus": "UNPAID",
                  "paymentMethod": "BANK",
                  "notes": "integration",
                  "additionalCharges": "0.0000",
                  "items": [{
                    "productId": %d,
                    "quantity": "4.0000",
                    "unitCost": "2.0000",
                    "discountAmount": "0.0000",
                    "taxRate": "0.0000"
                  }]
                }
                """.formatted(supplier.getId(), UUID.randomUUID().toString().substring(0, 8), rice.getId());

        MvcResult createdResult = mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchaseBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.supplierId").value(supplier.getId()))
                .andExpect(jsonPath("$.totalAmount").value(8.0))
                .andReturn();
        JsonNode created = objectMapper.readTree(createdResult.getResponse().getContentAsString());
        long purchaseId = created.path("id").asLong();
        long purchaseItemId = created.path("items").get(0).path("id").asLong();

        mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(purchaseBody))
                .andExpect(status().isConflict());

        byte[] invoiceBytes = "%PDF-1.7 integration invoice bytes".getBytes(StandardCharsets.UTF_8);
        mockMvc.perform(multipart("/api/v1/purchases/{id}/invoice", purchaseId)
                        .file(new MockMultipartFile("file", "integration.pdf", "application/pdf", invoiceBytes))
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.purchaseId").value(purchaseId));
        var invoiceDocument = invoiceDocuments.findByShop_IdAndPurchase_Id(shop.getId(), purchaseId).orElseThrow();
        byte[] encryptedInvoice = Files.readAllBytes(INVOICE_TEST_STORAGE.resolve(invoiceDocument.getStorageKey()));
        assertTrue(!java.util.Arrays.equals(invoiceBytes, encryptedInvoice), "Invoice must be encrypted at rest");
        mockMvc.perform(get("/api/v1/purchases/{id}/invoice", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .bytes(invoiceBytes));
        mockMvc.perform(multipart("/api/v1/purchases/{id}/invoice", purchaseId)
                        .file(new MockMultipartFile("file", "duplicate.pdf", "application/pdf", invoiceBytes))
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/purchases/{id}/invoice", purchaseId)
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isNotFound());

        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM purchases WHERE id = ? AND shop_id = ? AND supplier_id = ?",
                Long.class, purchaseId, shop.getId(), supplier.getId()));
        assertEquals(0, new BigDecimal("8.0000").compareTo(jdbc.queryForObject(
                "SELECT total_amount FROM purchases WHERE id = ?", BigDecimal.class, purchaseId)));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE shop_id = ? AND notification_type = 'PURCHASE_CREATED' "
                        + "AND related_entity_id = ?",
                Long.class, shop.getId(), purchaseId));

        mockMvc.perform(post("/api/v1/purchases/{id}/order", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ORDERED"));
        String receiveBody = """
                {"items":[{"purchaseItemId":%d,"receivedQuantity":"4.0000",
                  "batchNumber":"BATCH-1","expiryDate":"%s"}]}
                """.formatted(purchaseItemId, LocalDate.now().plusDays(2));
        MvcResult receivedResult = mockMvc.perform(post("/api/v1/purchases/{id}/receive", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(receiveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECEIVED"))
                .andExpect(jsonPath("$.items[0].receivedQuantity").value(4.0))
                .andReturn();
        JsonNode received = objectMapper.readTree(receivedResult.getResponse().getContentAsString());
        assertEquals(0, new BigDecimal("4.0000").compareTo(jdbc.queryForObject(
                "SELECT received_quantity FROM purchase_items WHERE id = ?", BigDecimal.class, purchaseItemId)));
        assertEquals("RECEIVED", jdbc.queryForObject(
                "SELECT status FROM purchases WHERE id = ?", String.class, purchaseId));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND purchase_item_id = ? "
                        + "AND movement_type = 'PURCHASE' AND quantity_delta = 4.0000",
                Long.class, shop.getId(), purchaseItemId));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM inventory_batches WHERE shop_id = ? AND purchase_item_id = ? "
                        + "AND batch_number = 'BATCH-1'",
                Long.class, shop.getId(), purchaseItemId));
        assertEquals(0, new BigDecimal("4.0000").compareTo(
                batches.findByShop_IdAndPurchaseItemId(shop.getId(), purchaseItemId).orElseThrow().getQuantity()));

        mockMvc.perform(patch("/api/v1/purchases/{id}/payment", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"paymentStatus":"PAID","paymentMethod":"UPI"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        assertEquals("PAID", jdbc.queryForObject(
                "SELECT payment_status FROM purchases WHERE id = ?", String.class, purchaseId));

        mockMvc.perform(get("/api/v1/purchases/{id}", purchaseId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(purchaseId))
                .andExpect(jsonPath("$.totalAmount").value(8.0))
                .andExpect(jsonPath("$.items[0].stockMovements[0].quantityAdded").value(4.0));
        mockMvc.perform(get("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .param("search", "INV-"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(purchaseId));
        mockMvc.perform(get("/api/v1/suppliers/{id}/purchases", supplier.getId())
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(purchaseId));
        mockMvc.perform(get("/api/v1/purchases/{id}", purchaseId)
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/suppliers/{id}/purchases", supplier.getId())
                        .header("Authorization", "Bearer " + foreignToken))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchaseBody.replace(
                                "\"supplierId\": " + supplier.getId(),
                                "\"supplierId\": " + foreignSupplier.getId())))
                .andExpect(status().is4xxClientError());
        mockMvc.perform(post("/api/v1/purchases")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(purchaseBody.replace(
                                "\"invoiceNumber\": \"INV-",
                                "\"invoiceNumber\": \"INV-FOREIGN-PRODUCT-").replace(
                                "\"productId\": " + rice.getId(),
                                "\"productId\": " + foreignProduct.getId())))
                .andExpect(status().isNotFound());

        String saleBody = """
                {"items":[{"productId":%d,"quantity":"1.0000","unitPrice":"5.0000"}],
                 "discountAmount":"0.0000","taxRate":"0.0000","paymentMethod":"TEST"}
                """.formatted(rice.getId());
        MvcResult saleResult = mockMvc.perform(post("/api/v1/sales")
                        .header("Authorization", "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(saleBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(5.0))
                .andReturn();
        JsonNode sale = objectMapper.readTree(saleResult.getResponse().getContentAsString());
        long saleId = sale.path("id").asLong();
        assertEquals(0, new BigDecimal("5.0000").compareTo(
                jdbc.queryForObject("SELECT total_amount FROM sales WHERE id = ?", BigDecimal.class, saleId)));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM sale_items WHERE shop_id = ? AND sale_id = ?",
                Long.class, shop.getId(), saleId));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND sale_item_id IN "
                        + "(SELECT id FROM sale_items WHERE sale_id = ?) AND movement_type = 'SALE' "
                        + "AND quantity_delta = -1.0000",
                Long.class, shop.getId(), saleId));
        mockMvc.perform(get("/api/v1/sales/{id}", saleId)
                        .header("Authorization", "Bearer " + ownerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saleId))
                .andExpect(jsonPath("$.totalAmount").value(5.0));
        assertEquals(0, new BigDecimal("3.0000").compareTo(
                movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId())));
        assertEquals(0, new BigDecimal("10.0000").compareTo(
                movements.sumQuantityByShopAndProduct(otherShop.getId(), foreignProduct.getId())));
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE shop_id = ? AND notification_type = 'LOW_STOCK' "
                        + "AND resolved_at IS NULL",
                Long.class, shop.getId()));

        expiryNotifications.checkExpiringBatches();
        expiryNotifications.checkExpiringBatches();
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE shop_id = ? AND notification_type = 'EXPIRY_WARNING'",
                Long.class, shop.getId()));
        Long lowStockId = jdbc.queryForObject(
                "SELECT id FROM notifications WHERE shop_id = ? AND notification_type = 'LOW_STOCK' "
                        + "AND resolved_at IS NULL",
                Long.class, shop.getId());
        notifications.resolve(shop.getId(), lowStockId);
        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM notifications WHERE id = ? AND resolved_at IS NOT NULL "
                        + "AND deduplication_key IS NULL",
                Long.class, lowStockId));
    }

    @Test
    void concurrentCumulativeReceiptsWriteEachStockDeltaOnlyOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        PurchaseResponse draft = purchaseService.create(
                new com.smartstock.auth.ShopOwnerPrincipal(owner.getId(), shop.getId()),
                new PurchaseRequest(supplier.getId(), Instant.now(), "RACE-" + suffix, LocalDate.now(),
                        com.smartstock.entities.PaymentStatus.UNPAID, null, null, BigDecimal.ZERO,
                        List.of(new PurchaseRequest.Item(rice.getId(), new BigDecimal("5.0000"),
                                new BigDecimal("2.0000"), BigDecimal.ZERO, BigDecimal.ZERO))));
        purchaseService.markOrdered(new com.smartstock.auth.ShopOwnerPrincipal(owner.getId(), shop.getId()),
                draft.id());
        long itemId = draft.items().getFirst().id();

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<CompletableFuture<PurchaseResponse>> receipts = java.util.stream.IntStream.range(0, 2)
                    .mapToObj(index -> CompletableFuture.supplyAsync(() -> {
                        ready.countDown();
                        try {
                            assertTrue(start.await(10, TimeUnit.SECONDS));
                            return purchaseService.receive(
                                    new com.smartstock.auth.ShopOwnerPrincipal(owner.getId(), shop.getId()),
                                    draft.id(),
                                    new ReceivePurchaseRequest(List.of(new ReceivePurchaseRequest.Item(
                                            itemId, new BigDecimal("5.0000")))));
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException(exception);
                        }
                    }, executor))
                    .toList();
            assertTrue(ready.await(10, TimeUnit.SECONDS));
            start.countDown();
            for (CompletableFuture<PurchaseResponse> receipt : receipts) {
                assertEquals(com.smartstock.entities.PurchaseStatus.RECEIVED, receipt.get(20, TimeUnit.SECONDS).status());
            }
        } finally {
            executor.shutdownNow();
        }

        assertEquals(1L, jdbc.queryForObject(
                "SELECT COUNT(*) FROM stock_movements WHERE shop_id = ? AND purchase_item_id = ? "
                        + "AND movement_type = 'PURCHASE'",
                Long.class, shop.getId(), itemId));
        assertEquals(0, new BigDecimal("5.0000").compareTo(
                movements.sumQuantityByShopAndProduct(shop.getId(), rice.getId())));
        assertEquals(0, new BigDecimal("5.0000").compareTo(jdbc.queryForObject(
                "SELECT received_quantity FROM purchase_items WHERE id = ?", BigDecimal.class, itemId)));
    }

    private String token(ShopOwner targetOwner, Shop targetShop) {
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("smartstock-api")
                .subject(targetOwner.getId().toString())
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(600))
                .claim("email", targetOwner.getEmail())
                .claim("shop_id", targetShop.getId())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
