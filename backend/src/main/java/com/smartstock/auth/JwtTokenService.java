package com.smartstock.auth;

import com.smartstock.entities.ShopOwner;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.stereotype.Service;

@Service
public class JwtTokenService {
    public static final String ISSUER = "smartstock-api";
    public static final Duration DEFAULT_ACCESS_TOKEN_LIFETIME = Duration.ofHours(8);

    private final JwtEncoder jwtEncoder;
    private final Clock clock;

    private final Duration accessTokenLifetime;

    public JwtTokenService(JwtEncoder jwtEncoder, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        this.accessTokenLifetime = DEFAULT_ACCESS_TOKEN_LIFETIME;
    }

    @org.springframework.beans.factory.annotation.Autowired
    public JwtTokenService(JwtEncoder jwtEncoder, Clock clock,
            @Value("${SMARTSTOCK_ACCESS_TOKEN_LIFETIME:PT8H}") String accessTokenLifetime) {
        this.jwtEncoder = jwtEncoder;
        this.clock = clock;
        Duration parsedLifetime = parseLifetime(accessTokenLifetime);
        if (parsedLifetime.isNegative() || parsedLifetime.isZero()) {
            throw new IllegalArgumentException("SMARTSTOCK_ACCESS_TOKEN_LIFETIME must be positive.");
        }
        this.accessTokenLifetime = parsedLifetime;
    }

    private static Duration parseLifetime(String value) {
        try {
            return Duration.parse(value);
        } catch (RuntimeException invalidDuration) {
            throw new IllegalArgumentException(
                    "SMARTSTOCK_ACCESS_TOKEN_LIFETIME must be an ISO-8601 duration, such as PT8H.", invalidDuration);
        }
    }

    public IssuedAccessToken issue(ShopOwner owner) {
        Instant issuedAt = clock.instant();
        Instant expiresAt = issuedAt.plus(accessTokenLifetime);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(owner.getId().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", owner.getEmail())
                .claim("shop_id", owner.getShop().getId())
                .build();
        String encodedToken = jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(),
                claims)).getTokenValue();
        return new IssuedAccessToken(encodedToken, expiresAt);
    }
}
