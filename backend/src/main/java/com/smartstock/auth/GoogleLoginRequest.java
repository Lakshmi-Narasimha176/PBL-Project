package com.smartstock.auth;
import jakarta.validation.constraints.NotBlank;
public record GoogleLoginRequest(@NotBlank String idToken) { }
