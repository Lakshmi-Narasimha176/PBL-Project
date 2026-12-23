package com.smartstock.auth;

/** Claims from a server-verified Firebase ID token. */
public record GoogleIdentity(String subject, String email, String displayName) {
}
