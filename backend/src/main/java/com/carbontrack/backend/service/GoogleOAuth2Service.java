package com.carbontrack.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Verifies Google OAuth2 ID tokens and access tokens directly with Google's
 * tokeninfo / userinfo endpoints (signature, issuer, expiry, audience, and
 * email verification). Never trusts client-decoded JWT payloads.
 */
@Service
public class GoogleOAuth2Service {

    private static final Logger logger = LoggerFactory.getLogger(GoogleOAuth2Service.class);
    private static final Set<String> VALID_ISSUERS = Set.of(
            "https://accounts.google.com",
            "accounts.google.com"
    );

    private final RestTemplate restTemplate;

    @Value("${spring.security.oauth2.client.registration.google.client-id:}")
    private String configuredClientId;

    public GoogleOAuth2Service() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(4000);
        factory.setReadTimeout(8000);
        this.restTemplate = new RestTemplate(factory);
    }

    GoogleOAuth2Service(RestTemplate restTemplate, String configuredClientId) {
        this.restTemplate = restTemplate;
        this.configuredClientId = configuredClientId;
    }

    public Map<String, Object> verifyGoogleToken(String token) {
        if (token == null || token.isBlank()) {
            throw new IllegalArgumentException("Google token is required");
        }
        String trimmed = token.trim();
        try {
            if (trimmed.split("\\.").length == 3) {
                return verifyIdTokenViaGoogle(trimmed);
            }
            return verifyAccessTokenViaGoogle(trimmed);
        } catch (HttpStatusCodeException e) {
            logger.warn("Google API rejected token (HTTP {})", e.getStatusCode());
            throw new IllegalArgumentException("Google rejected the provided token");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            logger.warn("Failed to verify Google token ({})", e.getClass().getSimpleName());
            throw new IllegalArgumentException("Google token verification failed");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> verifyIdTokenViaGoogle(String idToken) {
        URI uri = UriComponentsBuilder
                .fromUriString("https://oauth2.googleapis.com/tokeninfo")
                .queryParam("id_token", idToken)
                .build()
                .encode()
                .toUri();

        ResponseEntity<Map> response = restTemplate.getForEntity(uri, Map.class);
        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalArgumentException("Invalid Google ID token");
        }
        Map<String, Object> claims = response.getBody();
        if (claims.containsKey("error_description") || claims.containsKey("error")) {
            throw new IllegalArgumentException("Invalid Google ID token");
        }

        Object iss = claims.get("iss");
        if (iss == null || !VALID_ISSUERS.contains(String.valueOf(iss))) {
            throw new IllegalArgumentException("Invalid Google token issuer");
        }

        Object expObj = claims.get("exp");
        if (expObj == null) {
            throw new IllegalArgumentException("Google token missing expiry");
        }
        long expEpoch = Long.parseLong(String.valueOf(expObj));
        if (expEpoch <= Instant.now().getEpochSecond()) {
            throw new IllegalArgumentException("Google token has expired");
        }

        verifyAudience(claims.get("aud"));
        requireVerifiedEmailAndSub(claims);

        logger.info("Verified Google ID token via Google tokeninfo");
        return claims;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> verifyAccessTokenViaGoogle(String accessToken) {
        // Check token audience & expiry first when a real Google Client ID is configured
        if (hasRealClientId()) {
            URI tokenInfoUri = UriComponentsBuilder
                    .fromUriString("https://oauth2.googleapis.com/tokeninfo")
                    .queryParam("access_token", accessToken)
                    .build()
                    .encode()
                    .toUri();
            ResponseEntity<Map> infoResp = restTemplate.getForEntity(tokenInfoUri, Map.class);
            if (!infoResp.getStatusCode().is2xxSuccessful() || infoResp.getBody() == null) {
                throw new IllegalArgumentException("Invalid Google access token");
            }
            Map<String, Object> tokenInfo = infoResp.getBody();
            Object aud = tokenInfo.get("aud") != null ? tokenInfo.get("aud") : tokenInfo.get("azp");
            verifyAudience(aud);
        }

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        HttpEntity<Void> entity = new HttpEntity<>(headers);

        ResponseEntity<Map> response = restTemplate.exchange(
                "https://www.googleapis.com/oauth2/v3/userinfo",
                HttpMethod.GET,
                entity,
                Map.class
        );

        if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
            throw new IllegalArgumentException("Invalid Google access token");
        }
        Map<String, Object> claims = response.getBody();
        requireVerifiedEmailAndSub(claims);

        logger.info("Verified Google access token via Google userinfo");
        return claims;
    }

    private void verifyAudience(Object audObj) {
        if (!hasRealClientId()) {
            return;
        }
        if (audObj == null || !configuredClientId.trim().equals(String.valueOf(audObj).trim())) {
            throw new IllegalArgumentException("Google token audience mismatch");
        }
    }

    private void requireVerifiedEmailAndSub(Map<String, Object> claims) {
        Object email = claims.get("email");
        Object sub = claims.get("sub");
        if (email == null || String.valueOf(email).isBlank() || sub == null || String.valueOf(sub).isBlank()) {
            throw new IllegalArgumentException("Google token is missing required claims");
        }
        Object emailVerified = claims.get("email_verified");
        boolean verified = Boolean.TRUE.equals(emailVerified)
                || "true".equalsIgnoreCase(String.valueOf(emailVerified));
        if (!verified) {
            throw new IllegalArgumentException("Google email address is not verified");
        }
    }

    private boolean hasRealClientId() {
        if (configuredClientId == null) return false;
        String trimmed = configuredClientId.trim();
        return !trimmed.isEmpty()
                && !"google-client-id".equalsIgnoreCase(trimmed)
                && !trimmed.startsWith("YOUR_GOOGLE_CLIENT_ID");
    }
}
