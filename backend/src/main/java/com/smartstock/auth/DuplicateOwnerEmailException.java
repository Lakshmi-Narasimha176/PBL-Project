package com.smartstock.auth;

public class DuplicateOwnerEmailException extends RuntimeException {
    public DuplicateOwnerEmailException() {
        super("An owner account already exists for this email.");
    }
}
