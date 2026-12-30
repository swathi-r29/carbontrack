package com.carbontrack.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * GlobalCorsFilter — Guarantees CORS headers and OPTIONS preflight 200 OK responses
 * at highest precedence using an explicit origin allowlist (never reflecting arbitrary
 * origins alongside Access-Control-Allow-Credentials: true).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class GlobalCorsFilter extends OncePerRequestFilter {

    /**
     * Single source of truth for allowed request headers across GlobalCorsFilter and SecurityConfig.
     */
    public static final List<String> ALLOWED_HEADERS = List.of(
            "Authorization",
            "Content-Type",
            "Origin",
            "Accept",
            "Accept-Language",
            "Cache-Control",
            "Pragma",
            "X-Requested-With",
            "Access-Control-Request-Method",
            "Access-Control-Request-Headers"
    );

    public static final List<String> DEFAULT_ALLOWED_ORIGINS = List.of(
            "https://carbontrack-navy.vercel.app",
            "https://carbontrack-git-main-swathi-r29s-projects.vercel.app",
            "http://localhost:5173",
            "http://127.0.0.1:5173",
            "http://localhost:3000",
            "http://127.0.0.1:3000",
            "http://localhost",
            "http://localhost:80"
    );

    private static final String ALLOWED_HEADERS_VALUE = String.join(", ", ALLOWED_HEADERS);
    private final Set<String> allowedOrigins;

    public GlobalCorsFilter() {
        Set<String> origins = new LinkedHashSet<>(DEFAULT_ALLOWED_ORIGINS);
        String extra = System.getenv("CORS_ALLOWED_ORIGINS");
        if (extra != null && !extra.isBlank()) {
            origins.addAll(Arrays.stream(extra.split(","))
                    .map(String::trim)
                    .filter(s -> !s.isEmpty() && !"*".equals(s))
                    .collect(Collectors.toSet()));
        }
        this.allowedOrigins = Set.copyOf(origins);
    }

    public List<String> getAllowedOriginsList() {
        return List.copyOf(allowedOrigins);
    }

    public boolean isAllowedOrigin(String origin) {
        if (origin == null || origin.isBlank()) {
            return false;
        }
        String normalized = origin.trim();
        return allowedOrigins.contains(normalized);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String origin = request.getHeader("Origin");
        if (origin == null || origin.isBlank()) {
            origin = request.getHeader("origin");
        }

        if (origin != null && !origin.isBlank()) {
            if (isAllowedOrigin(origin)) {
                response.setHeader("Access-Control-Allow-Origin", origin.trim());
                response.setHeader("Access-Control-Allow-Credentials", "true");
                response.setHeader("Vary", "Origin");
                response.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, PATCH, DELETE, OPTIONS");
                response.setHeader("Access-Control-Allow-Headers", ALLOWED_HEADERS_VALUE);
                response.setHeader("Access-Control-Exposed-Headers", "Authorization");
                response.setHeader("Access-Control-Max-Age", "3600");
            } else if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
                response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                return;
            }
        }

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }

        filterChain.doFilter(request, response);
    }
}
