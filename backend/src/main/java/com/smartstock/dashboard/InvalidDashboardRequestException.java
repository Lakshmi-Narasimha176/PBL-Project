package com.smartstock.dashboard;

public class InvalidDashboardRequestException extends RuntimeException {
    public InvalidDashboardRequestException(String message) {
        super(message);
    }
}
