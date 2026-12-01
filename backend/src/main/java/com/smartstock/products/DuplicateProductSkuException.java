package com.smartstock.products;

public class DuplicateProductSkuException extends RuntimeException {
    public DuplicateProductSkuException() {
        super("A product with this SKU already exists in this shop.");
    }
}
