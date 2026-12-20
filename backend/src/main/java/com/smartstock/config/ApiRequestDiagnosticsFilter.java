package com.smartstock.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Logs failed API request metadata only; credentials, query strings, and bodies are excluded. */
@Component
@Order(Integer.MIN_VALUE + 10)
public class ApiRequestDiagnosticsFilter extends OncePerRequestFilter {
    static final String FAILURE_COMPONENT_ATTRIBUTE = ApiRequestDiagnosticsFilter.class.getName() + ".failureComponent";
    private static final Logger log = LoggerFactory.getLogger(ApiRequestDiagnosticsFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(request, response);
        if (request.getRequestURI().startsWith("/api/") && response.getStatus() >= 400) {
            Object component = request.getAttribute(FAILURE_COMPONENT_ATTRIBUTE);
            String defaultComponent = response.getStatus() == HttpServletResponse.SC_FORBIDDEN
                    && request.getHeader("Origin") != null
                    ? "spring-cors-filter" : "spring-web-filter-or-controller";
            log.warn("API request failed method={} path={} status={} component={}",
                    request.getMethod(), request.getRequestURI(), response.getStatus(),
                    component == null ? defaultComponent : component);
        }
    }
}
