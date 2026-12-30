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
import static org.junit.jupiter.api.Assertions.assertNull;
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
    void preflightAllowsRequiredFrontendHeadersForTrustedOrigin(String path, String method) throws Exception {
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
    void untrustedOriginIsRejectedAndNeverReflected() throws Exception {
        MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/api/auth/login");
        preflight.addHeader("Origin", "https://evil.example.com");
        preflight.addHeader("Access-Control-Request-Method", "POST");
        MockHttpServletResponse preflightResp = new MockHttpServletResponse();

        filter.doFilter(preflight, preflightResp, new MockFilterChain());

        assertEquals(403, preflightResp.getStatus());
        assertNull(preflightResp.getHeader("Access-Control-Allow-Origin"));

        MockHttpServletRequest post = new MockHttpServletRequest("POST", "/api/auth/login");
        post.addHeader("Origin", "https://evil.example.com");
        MockHttpServletResponse postResp = new MockHttpServletResponse();

        filter.doFilter(post, postResp, new MockFilterChain());

        assertNull(postResp.getHeader("Access-Control-Allow-Origin"));
        assertNull(postResp.getHeader("Access-Control-Allow-Credentials"));
    }

    @Test
    void securityConfigReusesCanonicalCorsAllowedHeadersAndOrigins() {
        SecurityConfig securityConfig = new SecurityConfig(null, null, filter);
        CorsConfigurationSource source = securityConfig.corsConfigurationSource();
        CorsConfiguration config = source.getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/auth/login"));

        assertNotNull(config);
        assertEquals(GlobalCorsFilter.ALLOWED_HEADERS, config.getAllowedHeaders());
        assertEquals(filter.getAllowedOriginsList(), config.getAllowedOrigins());
    }
}
