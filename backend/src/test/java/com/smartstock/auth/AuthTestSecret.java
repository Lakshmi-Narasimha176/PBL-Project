package com.smartstock.auth;

import java.security.SecureRandom;
import java.util.Base64;

public final class AuthTestSecret {
    private static final String VALUE = createValue();

    private AuthTestSecret() {
    }

    public static String value() {
        return VALUE;
    }

    private static String createValue() {
        byte[] key = new byte[32];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
