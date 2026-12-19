package com.smartstock.auth;

public class GoogleAccountSetupRequiredException extends RuntimeException {
    public GoogleAccountSetupRequiredException() {
        super("Complete your shop name and location to finish Google sign-in.");
    }
}
