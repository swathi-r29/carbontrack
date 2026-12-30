package com.carbontrack.backend.service;

import com.carbontrack.backend.controller.RecommendationController;
import com.carbontrack.backend.dto.ActivityAggregationDto;
import com.carbontrack.backend.dto.RecommendationDto;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.service.impl.RecommendationServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RecommendationServiceTest {

    private User userWithLanguage(Long id, String lang) {
        User u = new User();
        u.setId(id);
        u.setUsername("eco_user");
        u.setSustainabilityPreferences(lang == null ? null : "{\"language\":\"" + lang + "\"}");
        return u;
    }

    @Test
    void returnsLiveGeminiSourceLanguageTrendAndDeduplicatesActivitiesAndTips() {
        ActivityLogRepository repo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);
        GeminiClientService gemini = mock(GeminiClientService.class);

        when(security.getCurrentUser()).thenReturn(userWithLanguage(1L, "ta"));
        when(repo.sumEmissionsByUserAndDateRange(eq(1L), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(120.0) // current 30d
                .thenReturn(100.0); // previous 30d (+20.0%)
        when(repo.findTopEmissionsByActivityType(eq(1L), any(LocalDate.class), any()))
                .thenReturn(List.of(
                        new ActivityAggregationDto("Car_Petrol", 40.0),
                        new ActivityAggregationDto("car_petrol", 10.0),
                        new ActivityAggregationDto("bike", 0.0),
                        new ActivityAggregationDto("electricity_grid", 30.0)
                ));

        ArgumentCaptor<String> promptCaptor = ArgumentCaptor.forClass(String.class);
        when(gemini.generateRecommendationResult(promptCaptor.capture(), eq("car_petrol")))
                .thenReturn(new GeminiClientService.AiGenerationResult("Live Tamil car tip", true));
        when(gemini.generateRecommendationResult(promptCaptor.capture(), eq("electricity_grid")))
                .thenReturn(new GeminiClientService.AiGenerationResult("Live Tamil grid tip", true));

        RecommendationServiceImpl service = new RecommendationServiceImpl(repo, security, gemini);
        List<RecommendationDto> results = service.getPersonalisedRecommendations();

        assertEquals(2, results.size());
        assertEquals("car_petrol", results.get(0).getActivityType());
        assertEquals(50.0, results.get(0).getEmissions(), 0.001);
        assertEquals("Live Tamil car tip", results.get(0).getTip());
        assertEquals("GEMINI", results.get(0).getSource());
        assertEquals("ta", results.get(0).getLanguage());

        String firstPrompt = promptCaptor.getAllValues().get(0);
        assertTrue(firstPrompt.contains("Tamil"));
        assertTrue(firstPrompt.contains("up 20.0%"));
    }

    @Test
    void marksFallbackOnTimeoutEmptyResponseAndNeverLeaksApiKeyOrExceptionMessage() {
        RestTemplate rest = mock(RestTemplate.class);
        when(rest.postForObject(anyString(), any(), eq(String.class)))
                .thenThrow(new ResourceAccessException("Read timed out for https://example.test?key=SECRET_KEY_123456"));

        GeminiClientService realGemini = new GeminiClientService(rest, new ObjectMapper());
        ReflectionTestUtils.setField(realGemini, "geminiApiKey", "SECRET_KEY_123456");
        ReflectionTestUtils.setField(realGemini, "geminiApiUrl", "https://example.test/gemini");

        GeminiClientService.AiGenerationResult timeoutResult =
                realGemini.generateRecommendationResult("prompt", "car_petrol");
        assertFalse(timeoutResult.fromGemini());
        assertFalse(timeoutResult.text().contains("SECRET_KEY_123456"));
        assertFalse(timeoutResult.text().contains("Read timed out"));
        assertTrue(timeoutResult.text().toLowerCase().contains("petrol"));

        // Fresh service for blank Gemini response
        RestTemplate emptyRest = mock(RestTemplate.class);
        when(emptyRest.postForObject(anyString(), any(), eq(String.class)))
                .thenReturn("{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"   \"}]}}]}");
        GeminiClientService emptyGemini = new GeminiClientService(emptyRest, new ObjectMapper());
        ReflectionTestUtils.setField(emptyGemini, "geminiApiKey", "SECRET_KEY_123456");
        ReflectionTestUtils.setField(emptyGemini, "geminiApiUrl", "https://example.test/gemini");

        GeminiClientService.AiGenerationResult emptyResult =
                emptyGemini.generateRecommendationResult("prompt", "electricity_grid");
        assertFalse(emptyResult.fromGemini());
        assertTrue(emptyResult.text().toLowerCase().contains("electricity"));
    }

    @Test
    void emptyHistoryReturnsEmptyHistorySourceAndDeduplicatesIdenticalTips() {
        ActivityLogRepository repo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);
        GeminiClientService gemini = mock(GeminiClientService.class);

        when(security.getCurrentUser()).thenReturn(userWithLanguage(2L, "ar"));
        when(repo.sumEmissionsByUserAndDateRange(eq(2L), any(), any())).thenReturn(0.0);
        when(repo.findTopEmissionsByActivityType(eq(2L), any(), any())).thenReturn(List.of());

        RecommendationServiceImpl service = new RecommendationServiceImpl(repo, security, gemini);
        List<RecommendationDto> empty = service.getPersonalisedRecommendations();
        assertEquals(1, empty.size());
        assertEquals("EMPTY_HISTORY", empty.get(0).getSource());
        assertEquals("ar", empty.get(0).getLanguage());

        // Identical tips across different activities should be deduplicated
        when(repo.sumEmissionsByUserAndDateRange(eq(2L), any(), any())).thenReturn(20.0, 20.0);
        when(repo.findTopEmissionsByActivityType(eq(2L), any(), any())).thenReturn(List.of(
                new ActivityAggregationDto("bus", 12.0),
                new ActivityAggregationDto("train", 8.0)
        ));
        when(gemini.generateRecommendationResult(anyString(), anyString()))
                .thenReturn(new GeminiClientService.AiGenerationResult("Use transit wisely", true));

        List<RecommendationDto> deduped = service.getPersonalisedRecommendations("hi");
        assertEquals(1, deduped.size());
        assertEquals("hi", deduped.get(0).getLanguage());
    }

    @Test
    void controllerExtractsPrimaryAcceptLanguageTagAndFallsBackSafely() {
        RecommendationService service = mock(RecommendationService.class);
        when(service.getPersonalisedRecommendations("ta")).thenReturn(List.of());
        when(service.getPersonalisedRecommendations("en")).thenReturn(List.of());
        when(service.getPersonalisedRecommendations(null)).thenReturn(List.of());

        RecommendationController controller = new RecommendationController(service);

        ResponseEntity<List<RecommendationDto>> r1 = controller.getPersonalisedRecommendations("ta,en;q=0.9");
        assertEquals(200, r1.getStatusCode().value());
        verify(service).getPersonalisedRecommendations("ta");

        controller.getPersonalisedRecommendations("xx-ZZ,en;q=0.5");
        verify(service).getPersonalisedRecommendations("en");

        controller.getPersonalisedRecommendations(null);
        verify(service).getPersonalisedRecommendations(null);
    }
}
