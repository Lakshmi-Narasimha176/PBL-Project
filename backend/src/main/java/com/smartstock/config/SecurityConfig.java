package com.smartstock.config;

import com.smartstock.auth.ShopOwnerPrincipal;
import java.util.List;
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
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Converter<Jwt, ? extends AbstractAuthenticationToken> shopOwnerJwtConverter) throws Exception {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                            "/api/v1/health",
                            "/actuator/health",
                            "/actuator/health/liveness",
                            "/api/v1/auth/register",
                            "/api/v1/auth/login"
                            ,"/api/v1/auth/google"
                        ).permitAll()
                        .anyRequest().authenticated())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(shopOwnerJwtConverter)))
                .build();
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
