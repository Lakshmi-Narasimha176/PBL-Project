package com.smartstock.inventory;

public class InsufficientStockException extends RuntimeException {
    public InsufficientStockException() {
        super("The adjustment would make stock negative.");
    }
}
