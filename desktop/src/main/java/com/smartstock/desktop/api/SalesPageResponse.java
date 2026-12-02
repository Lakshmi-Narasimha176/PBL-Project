package com.smartstock.desktop.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SalesPageResponse(
        List<SaleResponse> content,
        PageableMetadata pageable,
        long totalElements,
        int totalPages,
        int size,
        int number,
        int numberOfElements,
        boolean first,
        boolean last,
        boolean empty) {
    public SalesPageResponse {
        content = content == null ? null : List.copyOf(content);
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PageableMetadata(
            int pageNumber,
            int pageSize,
            long offset,
            boolean paged,
            boolean unpaged) {
    }
}
