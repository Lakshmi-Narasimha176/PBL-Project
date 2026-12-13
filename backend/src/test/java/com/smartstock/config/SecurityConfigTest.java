package com.smartstock.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

class SecurityConfigTest {
    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void allowsOnlyExplicitOriginsWithoutCredentials() {
        CorsConfigurationSource source = securityConfig
                .corsConfigurationSource("https://smartstock.example, https://admin.smartstock.example");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/products");
        CorsConfiguration cors = source.getCorsConfiguration(request);

        assertEquals("https://smartstock.example", cors.checkOrigin("https://smartstock.example"));
        assertEquals("https://admin.smartstock.example", cors.checkOrigin("https://admin.smartstock.example"));
        assertNull(cors.checkOrigin("https://attacker.example"));
        assertFalse(cors.getAllowCredentials());
    }

    @Test
    void rejectsWildcardAndNonOriginEntries() {
        assertThrows(IllegalArgumentException.class, () -> securityConfig.corsConfigurationSource("*"));
        assertThrows(IllegalArgumentException.class,
                () -> securityConfig.corsConfigurationSource("https://smartstock.example/app"));
        assertThrows(IllegalArgumentException.class,
                () -> securityConfig.corsConfigurationSource("http://user:pass@smartstock.example"));
    }
}
