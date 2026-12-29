package com.carbontrack.backend.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GlobalCorsFilterTest {

    private final GlobalCorsFilter filter = new GlobalCorsFilter();

    @ParameterizedTest
    @CsvSource({
            "/api/auth/login, POST",
            "/api/auth/register/user, POST",
            "/api/auth/google/verify, POST",
            "/api/users/language, PUT",
            "/api/alerts/test-email, POST"
    })
    void preflightAllowsRequiredFrontendHeaders(String path, String method) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", path);
        request.addHeader("Origin", "https://carbontrack-navy.vercel.app");
        request.addHeader("Access-Control-Request-Method", method);
        request.addHeader("Access-Control-Request-Headers", "content-type,accept-language,cache-control,authorization");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertEquals("https://carbontrack-navy.vercel.app", response.getHeader("Access-Control-Allow-Origin"));
        assertEquals("true", response.getHeader("Access-Control-Allow-Credentials"));
        String allowedHeaders = response.getHeader("Access-Control-Allow-Headers");
        assertNotNull(allowedHeaders);
        assertTrue(allowedHeaders.contains("Accept-Language"), "Accept-Language must be allowed in CORS preflight");
        assertTrue(allowedHeaders.contains("Cache-Control"), "Cache-Control must be allowed in CORS preflight");
        assertTrue(allowedHeaders.contains("Authorization"), "Authorization must be allowed in CORS preflight");
        assertTrue(allowedHeaders.contains("Content-Type"), "Content-Type must be allowed in CORS preflight");
    }

    @Test
    void securityConfigReusesCanonicalCorsAllowedHeaders() {
        SecurityConfig securityConfig = new SecurityConfig(null, null);
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/auth/login"));

        assertNotNull(config);
        assertEquals(GlobalCorsFilter.ALLOWED_HEADERS, config.getAllowedHeaders());
    }
}
