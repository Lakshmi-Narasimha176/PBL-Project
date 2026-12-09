package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public final class NotificationPage {
    private final List<NotificationInfo> content;
    private final long totalElements;
    private final int totalPages;
    private final int number;
    private final int size;

    @JsonCreator
    public NotificationPage(@JsonProperty("content") List<NotificationInfo> content,
            @JsonProperty("totalElements") Long totalElements, @JsonProperty("totalPages") Integer totalPages,
            @JsonProperty("number") Integer number, @JsonProperty("size") Integer size,
            @JsonProperty("page") JsonNode page) {
        this.content = content == null ? List.of() : List.copyOf(content);
        this.totalElements = totalElements != null ? totalElements : nestedLong(page, "totalElements");
        this.totalPages = totalPages != null ? totalPages : nestedInt(page, "totalPages");
        this.number = number != null ? number : nestedInt(page, "number");
        this.size = size != null ? size : nestedInt(page, "size");
    }
    private static int nestedInt(JsonNode page, String key) {
        return page != null && page.hasNonNull(key) ? page.get(key).asInt() : 0;
    }
    private static long nestedLong(JsonNode page, String key) {
        return page != null && page.hasNonNull(key) ? page.get(key).asLong() : 0L;
    }
    public List<NotificationInfo> content() { return content; }
    public long totalElements() { return totalElements; }
    public int totalPages() { return totalPages; }
    public int number() { return number; }
    public int size() { return size; }
}
