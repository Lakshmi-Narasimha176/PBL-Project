package com.smartstock.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.smartstock.auth.AuthTestSecret;
import com.smartstock.auth.JwtTokenService;
import java.time.Clock;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

@SpringJUnitConfig(classes = {JwtConfiguration.class, JwtTokenService.class})
class JwtConfigurationContextTest {
    @Autowired
    private Clock clock;

    @Autowired
    private JwtTokenService jwtTokenService;

    @DynamicPropertySource
    static void jwtSecret(DynamicPropertyRegistry registry) {
        registry.add("smartstock.jwt.secret", AuthTestSecret::value);
    }

    @Test
    void registersUtcClockAndConstructsJwtTokenService() {
        assertNotNull(clock);
        assertEquals(ZoneOffset.UTC, clock.getZone());
        assertNotNull(jwtTokenService);
    }
}
