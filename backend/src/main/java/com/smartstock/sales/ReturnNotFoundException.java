package com.smartstock.sales;

public class ReturnNotFoundException extends RuntimeException {
    public ReturnNotFoundException() {
        super("The requested sale return was not found.");
    }
}
