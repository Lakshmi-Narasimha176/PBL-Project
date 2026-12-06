package com.smartstock.desktop.api;

import java.util.List;

public record SalesPage(List<SaleInfo> content, int number, int size, long totalElements, int totalPages) {}
