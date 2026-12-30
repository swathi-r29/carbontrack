package com.carbontrack.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleOAuth2ServiceTest {

    private static final String CLIENT_ID = "123456-test.apps.googleusercontent.com";

    @Test
    void forgedJwtIsRejectedWhenGoogleRejectsIt() {
        RestTemplate rt = mock(RestTemplate.class);
        when(rt.getForEntity(any(URI.class), eq(Map.class)))
                .thenThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST, "Invalid Value"));

        GoogleOAuth2Service svc = new GoogleOAuth2Service(rt, CLIENT_ID);
        String forged = "eyJhbGciOiJub25lIn0.eyJlbWFpbCI6ImFkbWluQGNhcmJvbnRyYWNrLm9yZyIsInN1YiI6IjEiLCJlbWFpbF92ZXJpZmllZCI6dHJ1ZX0.sig";

        assertThrows(IllegalArgumentException.class, () -> svc.verifyGoogleToken(forged));
    }

    @Test
    void validIdTokenWithMatchingAudienceAndVerifiedEmailPasses() {
        RestTemplate rt = mock(RestTemplate.class);
        long futureExp = Instant.now().getEpochSecond() + 3600;
        Map<String, Object> body = Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", String.valueOf(futureExp),
                "sub", "google-sub-1",
                "email", "user@example.com",
                "email_verified", "true"
        );
        when(rt.getForEntity(any(URI.class), eq(Map.class))).thenReturn(ResponseEntity.ok(body));

        GoogleOAuth2Service svc = new GoogleOAuth2Service(rt, CLIENT_ID);
        Map<String, Object> claims = svc.verifyGoogleToken("a.b.c");

        assertEquals("user@example.com", claims.get("email"));
    }

    @Test
    void idTokenWithWrongAudienceIsRejected() {
        RestTemplate rt = mock(RestTemplate.class);
        Map<String, Object> body = Map.of(
                "iss", "https://accounts.google.com",
                "aud", "attacker-client-id.apps.googleusercontent.com",
                "exp", String.valueOf(Instant.now().getEpochSecond() + 3600),
                "sub", "1",
                "email", "victim@example.com",
                "email_verified", "true"
        );
        when(rt.getForEntity(any(URI.class), eq(Map.class))).thenReturn(ResponseEntity.ok(body));

        GoogleOAuth2Service svc = new GoogleOAuth2Service(rt, CLIENT_ID);
        assertThrows(IllegalArgumentException.class, () -> svc.verifyGoogleToken("a.b.c"));
    }

    @Test
    void idTokenWithUnverifiedEmailOrExpiredOrBadIssuerIsRejected() {
        RestTemplate rt = mock(RestTemplate.class);
        GoogleOAuth2Service svc = new GoogleOAuth2Service(rt, CLIENT_ID);

        when(rt.getForEntity(any(URI.class), eq(Map.class))).thenReturn(ResponseEntity.ok(Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", String.valueOf(Instant.now().getEpochSecond() + 3600),
                "sub", "1",
                "email", "victim@example.com",
                "email_verified", "false"
        )));
        assertThrows(IllegalArgumentException.class, () -> svc.verifyGoogleToken("a.b.c"));

        when(rt.getForEntity(any(URI.class), eq(Map.class))).thenReturn(ResponseEntity.ok(Map.of(
                "iss", "https://accounts.google.com",
                "aud", CLIENT_ID,
                "exp", String.valueOf(Instant.now().getEpochSecond() - 10),
                "sub", "1",
                "email", "victim@example.com",
                "email_verified", "true"
        )));
        assertThrows(IllegalArgumentException.class, () -> svc.verifyGoogleToken("a.b.c"));

        when(rt.getForEntity(any(URI.class), eq(Map.class))).thenReturn(ResponseEntity.ok(Map.of(
                "iss", "https://evil.example.com",
                "aud", CLIENT_ID,
                "exp", String.valueOf(Instant.now().getEpochSecond() + 3600),
                "sub", "1",
                "email", "victim@example.com",
                "email_verified", "true"
        )));
        assertThrows(IllegalArgumentException.class, () -> svc.verifyGoogleToken("a.b.c"));
    }
}
