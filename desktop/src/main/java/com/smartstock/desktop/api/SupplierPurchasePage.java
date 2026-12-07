package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public final class SupplierPurchasePage {
    private final List<Purchase> content;
    private final long totalElements;
    private final int totalPages;
    private final int number;
    private final int size;

    @JsonCreator
    public SupplierPurchasePage(@JsonProperty("content") List<Purchase> content,
            @JsonProperty("totalElements") Long totalElements, @JsonProperty("totalPages") Integer totalPages,
            @JsonProperty("number") Integer number, @JsonProperty("size") Integer size,
            @JsonProperty("page") JsonNode page) {
        this.content = content == null ? List.of() : List.copyOf(content);
        this.totalElements = totalElements != null ? totalElements : nestedLong(page, "totalElements");
        this.totalPages = totalPages != null ? totalPages : nestedInt(page, "totalPages");
        this.number = number != null ? number : nestedInt(page, "number");
        this.size = size != null ? size : nestedInt(page, "size");
    }
    private static int nestedInt(JsonNode page, String key) { return page != null && page.hasNonNull(key) ? page.get(key).asInt() : 0; }
    private static long nestedLong(JsonNode page, String key) { return page != null && page.hasNonNull(key) ? page.get(key).asLong() : 0L; }
    public List<Purchase> content() { return content; }
    public long totalElements() { return totalElements; }
    public int totalPages() { return totalPages; }
    public int number() { return number; }
    public int size() { return size; }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Purchase(Long id, Long supplierId, String supplierName, Instant purchasedAt, String invoiceNumber,
            LocalDate invoiceDate, String paymentStatus, String paymentMethod, String notes, String status,
            BigDecimal subtotal, BigDecimal discountAmount, BigDecimal taxAmount, BigDecimal additionalCharges,
            BigDecimal totalAmount, List<Item> items, Instant createdAt, Instant updatedAt) { }
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Item(Long id, Long productId, String productName, String sku, int lineNumber, BigDecimal quantity,
            BigDecimal receivedQuantity, BigDecimal remainingQuantity, String unit, BigDecimal unitCost,
            BigDecimal discountAmount, BigDecimal taxRate, BigDecimal taxAmount, BigDecimal lineTotal) { }
}
