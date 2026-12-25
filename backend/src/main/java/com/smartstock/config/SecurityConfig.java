package com.smartstock.config;

import com.smartstock.auth.ShopOwnerPrincipal;
import java.net.URI;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, ? extends AbstractAuthenticationToken> shopOwnerJwtConverter,
            CorsConfigurationSource corsConfigurationSource,
            AuthenticationEntryPoint apiAuthenticationEntryPoint,
            AccessDeniedHandler apiAccessDeniedHandler) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                            "/api/v1/health",
                            "/actuator/health",
                            "/actuator/health/liveness",
                            "/api/v1/auth/register",
                            "/api/v1/auth/login",
                            "/api/v1/auth/google"
                        ).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(apiAuthenticationEntryPoint)
                        .accessDeniedHandler(apiAccessDeniedHandler))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .authenticationEntryPoint(apiAuthenticationEntryPoint)
                        .accessDeniedHandler(apiAccessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(shopOwnerJwtConverter)))
                .build();
    }

    @Bean
    AuthenticationEntryPoint apiAuthenticationEntryPoint() {
        BearerTokenAuthenticationEntryPoint delegate = new BearerTokenAuthenticationEntryPoint();
        return (request, response, exception) -> {
            request.setAttribute(ApiRequestDiagnosticsFilter.FAILURE_COMPONENT_ATTRIBUTE,
                    "spring-security-authentication");
            delegate.commence(request, response, exception);
        };
    }

    @Bean
    AccessDeniedHandler apiAccessDeniedHandler() {
        BearerTokenAccessDeniedHandler delegate = new BearerTokenAccessDeniedHandler();
        return (request, response, exception) -> {
            request.setAttribute(ApiRequestDiagnosticsFilter.FAILURE_COMPONENT_ATTRIBUTE,
                    "spring-security-authorization");
            delegate.handle(request, response, exception);
        };
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${smartstock.cors.allowed-origins:}") String configuredOrigins) {
        List<String> origins = Arrays.stream(configuredOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .peek(SecurityConfig::validateOrigin)
                .distinct()
                .toList();
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(origins);
        cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin"));
        cors.setExposedHeaders(List.of("Location"));
        cors.setAllowCredentials(false);
        cors.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", cors);
        return source;
    }

    private static void validateOrigin(String origin) {
        if ("*".equals(origin)) {
            throw new IllegalArgumentException("SMARTSTOCK_CORS_ALLOWED_ORIGINS must list exact origins; wildcard is not allowed.");
        }
        try {
            URI uri = URI.create(origin);
            if (!List.of("http", "https").contains(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || (uri.getRawPath() != null && !uri.getRawPath().isEmpty() && !"/".equals(uri.getRawPath()))) {
                throw new IllegalArgumentException("SMARTSTOCK_CORS_ALLOWED_ORIGINS entries must be HTTP(S) origins without paths or credentials.");
            }
            if (!origin.equals(uri.getScheme() + "://" + uri.getRawAuthority())) {
                throw new IllegalArgumentException("SMARTSTOCK_CORS_ALLOWED_ORIGINS entries must be exact HTTP(S) origins.");
            }
        } catch (IllegalArgumentException invalid) {
            throw new IllegalArgumentException("Invalid SMARTSTOCK_CORS_ALLOWED_ORIGINS entry: " + origin, invalid);
        }
    }

    @Bean
    Converter<Jwt, ? extends AbstractAuthenticationToken> shopOwnerJwtConverter() {
        return jwt -> {
            try {
                long ownerId = Long.parseLong(jwt.getSubject());
                Object shopClaim = jwt.getClaim("shop_id");
                if (!(shopClaim instanceof Number shopNumber) || ownerId < 1 || shopNumber.longValue() < 1) {
                    throw new JwtException("Required shop owner claims are missing.");
                }
                ShopOwnerPrincipal principal = new ShopOwnerPrincipal(ownerId, shopNumber.longValue());
                return UsernamePasswordAuthenticationToken.authenticated(
                        principal,
                        jwt,
                        List.of(new SimpleGrantedAuthority("ROLE_SHOP_OWNER")));
            } catch (NumberFormatException exception) {
                throw new JwtException("The shop owner token subject is invalid.", exception);
            }
        };
    }

    @Bean
    UserDetailsService disabledPasswordAuthentication() {
        return username -> {
            throw new UsernameNotFoundException("Username/password authentication is disabled.");
        };
    }
}
