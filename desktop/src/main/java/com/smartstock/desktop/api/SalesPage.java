package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/** Tolerates Spring Data's extra page metadata and its nested page metadata form. */
@JsonIgnoreProperties(ignoreUnknown = true)
public final class SalesPage {
    private final List<SaleInfo> content;
    private final int number;
    private final int size;
    private final long totalElements;
    private final int totalPages;

    @JsonCreator
    public SalesPage(
            @JsonProperty("content") List<SaleInfo> content,
            @JsonProperty("number") Integer number,
            @JsonProperty("size") Integer size,
            @JsonProperty("totalElements") Long totalElements,
            @JsonProperty("totalPages") Integer totalPages,
            @JsonProperty("page") JsonNode page) {
        this.content = content == null ? List.of() : List.copyOf(content);
        this.number = number != null ? number : nestedInt(page, "number");
        this.size = size != null ? size : nestedInt(page, "size");
        this.totalElements = totalElements != null ? totalElements : nestedLong(page, "totalElements");
        this.totalPages = totalPages != null ? totalPages : nestedInt(page, "totalPages");
    }

    private static int nestedInt(JsonNode page, String name) {
        return page != null && page.hasNonNull(name) ? page.get(name).asInt() : 0;
    }

    private static long nestedLong(JsonNode page, String name) {
        return page != null && page.hasNonNull(name) ? page.get(name).asLong() : 0L;
    }

    public List<SaleInfo> content() { return content; }
    public int number() { return number; }
    public int size() { return size; }
    public long totalElements() { return totalElements; }
    public int totalPages() { return totalPages; }
}
