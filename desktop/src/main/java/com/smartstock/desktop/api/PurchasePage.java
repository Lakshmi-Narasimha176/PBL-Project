package com.smartstock.desktop.api;

import java.util.List;

public record PurchasePage(
        List<PurchaseSummary> content,
        int number,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {
}
