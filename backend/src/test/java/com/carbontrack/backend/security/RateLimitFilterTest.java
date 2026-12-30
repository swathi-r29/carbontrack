package com.carbontrack.backend.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class RateLimitFilterTest {

    @Test
    void enforcesPerIpLimitAndReturns429WithRetryAfter() throws Exception {
        RateLimitFilter filter = new RateLimitFilter();

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("POST", "/api/alerts/test-email");
            req.addHeader("X-Forwarded-For", "203.0.113.10");
            MockHttpServletResponse resp = new MockHttpServletResponse();
            filter.doFilter(req, resp, new MockFilterChain());
            assertEquals(200, resp.getStatus());
        }

        MockHttpServletRequest blocked = new MockHttpServletRequest("POST", "/api/alerts/test-email");
        blocked.addHeader("X-Forwarded-For", "203.0.113.10");
        MockHttpServletResponse blockedResp = new MockHttpServletResponse();
        filter.doFilter(blocked, blockedResp, new MockFilterChain());
        assertEquals(429, blockedResp.getStatus());
        assertNotNull(blockedResp.getHeader("Retry-After"));

        // Different IP is unaffected
        MockHttpServletRequest other = new MockHttpServletRequest("POST", "/api/alerts/test-email");
        other.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse otherResp = new MockHttpServletResponse();
        filter.doFilter(other, otherResp, new MockFilterChain());
        assertEquals(200, otherResp.getStatus());
    }
}
