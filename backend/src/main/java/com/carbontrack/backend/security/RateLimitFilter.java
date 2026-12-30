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
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;

/**
 * Lightweight per-IP sliding-window rate limiter protecting auth, AI, OCR, and
 * outbound email endpoints against brute-force and quota-exhaustion abuse.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final long WINDOW_MS = 60_000L;
    private static final int MAX_TRACKED_KEYS = 5_000;

    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String path = request.getRequestURI();
        Rule rule = resolveRule(path);
        if (rule == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = extractClientIp(request);
        String key = rule.name + ":" + clientIp;
        long now = System.currentTimeMillis();

        if (buckets.size() > MAX_TRACKED_KEYS) {
            pruneStaleBuckets(now);
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ConcurrentLinkedDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && now - timestamps.peekFirst() >= WINDOW_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= rule.maxPerMinute) {
                long oldest = timestamps.peekFirst() != null ? timestamps.peekFirst() : now;
                long retryAfterSec = Math.max(1L, (WINDOW_MS - (now - oldest) + 999L) / 1000L);
                response.setStatus(429);
                response.setContentType("application/json");
                response.setHeader("Retry-After", String.valueOf(retryAfterSec));
                response.getWriter().write("{\"error\":\"Too many requests. Please try again in " + retryAfterSec + " seconds.\"}");
                return;
            }
            timestamps.addLast(now);
        }

        filterChain.doFilter(request, response);
    }

    private Rule resolveRule(String path) {
        if (path == null) return null;
        if (path.startsWith("/api/alerts/test-email") || path.startsWith("/api/alerts/send-suggestions-email")) {
            return new Rule("email", 5);
        }
        if (path.startsWith("/api/activity-logs/scan")) {
            return new Rule("scan", 10);
        }
        if (path.startsWith("/api/ai/") || path.equals("/api/chat")) {
            return new Rule("ai", 20);
        }
        if (path.startsWith("/api/auth/forgot-password") || path.startsWith("/api/auth/reset-password")) {
            return new Rule("pwd", 10);
        }
        if (path.startsWith("/api/auth/login") || path.startsWith("/api/auth/register") || path.startsWith("/api/auth/google")) {
            return new Rule("auth", 30);
        }
        return null;
    }

    private String extractClientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }

    private void pruneStaleBuckets(long now) {
        buckets.entrySet().removeIf(entry -> {
            Deque<Long> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && now - q.peekFirst() >= WINDOW_MS) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }

    private record Rule(String name, int maxPerMinute) {}
}
