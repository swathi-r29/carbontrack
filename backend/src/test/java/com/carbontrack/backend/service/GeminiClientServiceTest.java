package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.ChatMessageRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GeminiClientServiceTest {

    @Test
    void emptyAndPlaceholderKeysUsePersonalizedFallbackInsteadOfTrafficError() {
        RestTemplate rest = mock(RestTemplate.class);
        GeminiClientService service = new GeminiClientService(rest, new ObjectMapper());
        ReflectionTestUtils.setField(service, "geminiApiUrl", "https://example.test/gemini");

        ActivityLog log = new ActivityLog();
        log.setCategory("transport");
        log.setActivityType("car_petrol");
        log.setAmount(20.0);
        log.setUnit("km");
        log.setCalculatedEmissions(3.6);
        log.setLogDate(LocalDate.now());

        for (String key : new String[]{"", "your-gemini-api-key-here", "YOUR_API_KEY_HERE", "dummy-test-key"}) {
            ReflectionTestUtils.setField(service, "geminiApiKey", key);
            String reply = service.generateChatResponse(
                    "What is my total carbon footprint?",
                    List.of(),
                    "context",
                    "mouli",
                    "mouli@example.com",
                    42.5,
                    3.6,
                    List.of(log)
            );
            assertFalse(reply.contains("high traffic"), "Should use personalized fallback for key: " + key);
            assertTrue(reply.contains("42.50"), "Reply should include user footprint for key: " + key);
        }

        verifyNoInteractions(rest);
    }

    @Test
    void chatResponseIncludesHistoryWhenGeminiKeyConfigured() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.postForObject(anyString(), any(), eq(String.class)))
                .thenReturn("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Gemini reply\"}]}}]}");

        GeminiClientService service = new GeminiClientService(rest, new ObjectMapper());
        ReflectionTestUtils.setField(service, "geminiApiKey", "AIzaSyValidLookingTestKey123456");
        ReflectionTestUtils.setField(service, "geminiApiUrl", "https://example.test/gemini");

        ChatMessageRequest.ChatTurn turn = new ChatMessageRequest.ChatTurn();
        turn.setRole("user");
        turn.setText("Previous question");

        String reply = service.generateChatResponse("Follow-up question", List.of(turn), "ctx");
        assertEquals("Gemini reply", reply);

        verify(rest).postForObject(
                contains("key=AIzaSyValidLookingTestKey123456"),
                argThat(req -> {
                    @SuppressWarnings("unchecked")
                    var body = (Map<String, Object>) ((org.springframework.http.HttpEntity<?>) req).getBody();
                    @SuppressWarnings("unchecked")
                    var contents = (List<Map<String, Object>>) body.get("contents");
                    return contents != null && contents.size() == 2;
                }),
                eq(String.class)
        );
    }

    @Test
    void emptyCandidatesFallsBackGracefullyWithoutNullPointer() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.postForObject(anyString(), any(), eq(String.class)))
                .thenReturn("{\"candidates\":[]}");

        GeminiClientService service = new GeminiClientService(rest, new ObjectMapper());
        ReflectionTestUtils.setField(service, "geminiApiKey", "AIzaSyValidLookingTestKey123456");
        ReflectionTestUtils.setField(service, "geminiApiUrl", "https://example.test/gemini");

        String reply = service.generateChatResponse(
                "hi",
                List.of(),
                "ctx",
                "mouli",
                "mouli@example.com",
                12.0,
                0.0,
                List.of()
        );
        assertTrue(reply.contains("CarbonBot"));
        assertTrue(reply.contains("12.00"));
    }
}
