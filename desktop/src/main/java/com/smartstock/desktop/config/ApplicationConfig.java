package com.smartstock.desktop.config;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Properties;

public record ApplicationConfig(URI backendBaseUri) {
    private static final String BASE_URL_PROPERTY = "smartstock.api.base-url";
    private static final String BASE_URL_ENVIRONMENT_VARIABLE = "SMARTSTOCK_API_BASE_URL";

    public static ApplicationConfig load() {
        Properties defaults = new Properties();
        try (InputStream input = ApplicationConfig.class.getResourceAsStream("/application.properties")) {
            if (input == null) {
                throw new IllegalStateException("Missing application.properties on the desktop classpath");
            }
            defaults.load(input);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load desktop application configuration", exception);
        }

        String configuredUrl = System.getProperty(BASE_URL_PROPERTY);
        if (configuredUrl == null || configuredUrl.isBlank()) {
            configuredUrl = System.getenv(BASE_URL_ENVIRONMENT_VARIABLE);
        }
        if (configuredUrl == null || configuredUrl.isBlank()) {
            configuredUrl = defaults.getProperty(BASE_URL_PROPERTY);
        }
        if (configuredUrl == null || configuredUrl.isBlank()) {
            throw new IllegalStateException("No backend base URL is configured");
        }

        URI baseUri = URI.create(configuredUrl);
        String scheme = baseUri.getScheme();
        if (!baseUri.isAbsolute()
                || baseUri.getHost() == null
                || baseUri.getUserInfo() != null
                || baseUri.getQuery() != null
                || baseUri.getFragment() != null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new IllegalArgumentException(
                    "Backend base URL must be an absolute HTTP(S) URL without credentials, query, or fragment");
        }
        return new ApplicationConfig(baseUri);
    }

    public URI healthEndpoint() {
        return backendBaseUri.resolve("/api/v1/health");
    }
}
