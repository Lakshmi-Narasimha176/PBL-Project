package com.smartstock.desktop.analytics.data;

import com.smartstock.desktop.analytics.model.InventorySnapshot;
import com.smartstock.desktop.analytics.model.Product;
import com.smartstock.desktop.analytics.model.PurchaseTransaction;
import com.smartstock.desktop.analytics.model.SalesTransaction;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record MockDataset(
        List<Product> products,
        List<SalesTransaction> sales,
        List<PurchaseTransaction> purchases,
        List<InventorySnapshot> inventory,
        LocalDate asOfDate,
        Map<Long, Product> productsById) {

    public MockDataset(
            List<Product> products,
            List<SalesTransaction> sales,
            List<PurchaseTransaction> purchases,
            List<InventorySnapshot> inventory,
            LocalDate asOfDate) {
        this(products, sales, purchases, inventory, asOfDate,
                products.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(Product::id, product -> product)));
    }

    public MockDataset {
        products = List.copyOf(products);
        sales = List.copyOf(sales);
        purchases = List.copyOf(purchases);
        inventory = List.copyOf(inventory);
        productsById = Map.copyOf(productsById);
    }
}
