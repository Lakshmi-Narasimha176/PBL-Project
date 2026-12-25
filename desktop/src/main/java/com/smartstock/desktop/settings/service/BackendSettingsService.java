package com.smartstock.desktop.settings.service;

import com.smartstock.desktop.api.BackendApi;
import com.smartstock.desktop.api.ShopProfileResponse;
import com.smartstock.desktop.api.UpdateProfileRequest;
import com.smartstock.desktop.settings.model.ApplicationSettings;
import com.smartstock.desktop.settings.model.ShopProfile;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Settings service backed by the authenticated backend API.
 * Shop profile is loaded from and persisted to /api/v1/auth/profile.
 * Application preferences (appearance, regional, notifications, inventory) remain in-session memory.
 */
public final class BackendSettingsService {

    private static final String PHONE_PATTERN = "^(?:\\+91[- ]?)?[6-9]\\d{9}$";
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}$", Pattern.CASE_INSENSITIVE);
    private static final String PIN_CODE_PATTERN = "^[1-9]\\d{5}$";

    private final BackendApi backendApi;
    private final SettingsService delegate;
    private volatile ShopProfile cachedProfile;

    public BackendSettingsService(BackendApi backendApi) {
        this.backendApi = Objects.requireNonNull(backendApi);
        this.delegate = new SettingsService(new com.smartstock.desktop.settings.data.MockSettingsRepository());
    }

    // ── Delegation to in-memory service ──────────────────────────────────────

    public ApplicationSettings settings() {
        return delegate.settings();
    }

    public void setLowStockThreshold(int threshold) {
        delegate.setLowStockThreshold(threshold);
    }

    public void setExpiryWarningDays(int days) {
        delegate.setExpiryWarningDays(days);
    }

    public void restoreNotificationDefaults() {
        delegate.restoreNotificationDefaults();
    }

    // ── Backend-backed shop profile ───────────────────────────────────────────

    /**
     * Returns the last cached backend profile, or an empty profile before the first backend load.
     */
    public ShopProfile profile() {
        ShopProfile cached = cachedProfile;
        return cached != null ? cached : new ShopProfile("", "", "", "", "", "", "", "", "");
    }

    public ShopProfile cancelProfileChanges() {
        return profile();
    }

    /**
     * Asynchronously refresh the profile from the backend.
     */
    public CompletableFuture<ShopProfile> refreshProfile() {
        return backendApi.getShopProfile()
                .thenApply(response -> {
                    ShopProfile p = fromResponse(response);
                    cachedProfile = p;
                    return p;
                });
    }

    /**
     * Validate fields locally, then asynchronously save to the backend.
     * Returns a future with an error map — empty map means success and the cache is updated.
     */
    public CompletableFuture<Map<String, String>> saveProfileAsync(ShopProfile draft) {
        Map<String, String> errors = validateProfile(draft);
        if (!errors.isEmpty()) {
            return CompletableFuture.completedFuture(errors);
        }

        UpdateProfileRequest request = new UpdateProfileRequest(
                draft.getShopName(),
                draft.getOwnerName(),
                (draft.getCity() + (draft.getState().isBlank() ? "" : ", " + draft.getState())).trim(),
                draft.getPhoneNumber().isBlank() ? null : draft.getPhoneNumber(),
                draft.getEmailAddress().isBlank() ? null : draft.getEmailAddress(),
                draft.getShopCategory().isBlank() ? null : draft.getShopCategory(),
                draft.getFullAddress().isBlank() ? null : draft.getFullAddress(),
                draft.getCity().isBlank() ? null : draft.getCity(),
                draft.getState().isBlank() ? null : draft.getState(),
                draft.getPinCode().isBlank() ? null : draft.getPinCode());

        return backendApi.updateShopProfile(request)
                .thenApply(response -> {
                    cachedProfile = fromResponse(response);
                    return Map.<String, String>of();
                })
                .exceptionally(error -> {
                    Map<String, String> apiErrors = new LinkedHashMap<>();
                    apiErrors.put("_api", describe(error));
                    return apiErrors;
                });
    }

    public Map<String, String> validateProfile(ShopProfile profile) {
        Objects.requireNonNull(profile);
        Map<String, String> errors = new LinkedHashMap<>();
        requireText(errors, "shopName", profile.getShopName(), "Shop name is required.");
        requireText(errors, "ownerName", profile.getOwnerName(), "Owner name is required.");
        String phone = profile.getPhoneNumber().trim();
        if (!phone.isBlank() && !phone.matches(PHONE_PATTERN)) {
            errors.put("phoneNumber", "Enter a valid 10-digit Indian mobile number.");
        }
        String email = profile.getEmailAddress().trim();
        if (!email.isBlank() && !EMAIL_PATTERN.matcher(email).matches()) {
            errors.put("emailAddress", "Enter a valid email address.");
        }
        String pin = profile.getPinCode().trim();
        if (!pin.isBlank() && !pin.matches(PIN_CODE_PATTERN)) {
            errors.put("pinCode", "Enter a valid 6-digit Indian PIN code.");
        }
        return Map.copyOf(errors);
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private static ShopProfile fromResponse(ShopProfileResponse r) {
        return new ShopProfile(
                nvl(r.shopName()),
                nvl(r.ownerName()),
                nvl(r.phoneNumber()),
                nvl(r.emailAddress()),
                nvl(r.shopCategory()),
                nvl(r.fullAddress()),
                nvl(r.city()),
                nvl(r.state()),
                nvl(r.pinCode()));
    }

    private static String nvl(String s) {
        return s == null ? "" : s;
    }

    private static void requireText(Map<String, String> errors, String field, String value, String message) {
        if (value == null || value.isBlank()) {
            errors.put(field, message);
        }
    }

    private static String describe(Throwable error) {
        Throwable cause = error;
        while (cause instanceof java.util.concurrent.CompletionException && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String msg = cause.getMessage();
        return (msg == null || msg.isBlank()) ? "Failed to save profile." : msg;
    }
}
