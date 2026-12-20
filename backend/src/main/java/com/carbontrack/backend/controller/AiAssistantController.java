package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.ChatMessageRequest;
import com.carbontrack.backend.dto.ChatMessageResponse;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.service.ActivityLoggingService;
import com.carbontrack.backend.service.GeminiClientService;
import com.carbontrack.backend.service.SecurityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/ai")
public class AiAssistantController {

    private final GeminiClientService geminiClientService;
    private final ActivityLoggingService activityLoggingService;
    private final SecurityService securityService;
    private final ActivityLogRepository activityLogRepository;

    public AiAssistantController(GeminiClientService geminiClientService,
                                 ActivityLoggingService activityLoggingService,
                                 SecurityService securityService,
                                 ActivityLogRepository activityLogRepository) {
        this.geminiClientService = geminiClientService;
        this.activityLoggingService = activityLoggingService;
        this.securityService = securityService;
        this.activityLogRepository = activityLogRepository;
    }

    @PostMapping("/chat")
    public ResponseEntity<ChatMessageResponse> chat(@RequestBody ChatMessageRequest request) {
        if (request.getMessage() == null || request.getMessage().isBlank()) {
            return ResponseEntity.badRequest().body(new ChatMessageResponse("Please enter a question or message for CarbonBot!"));
        }

        String username = null;
        String email = null;
        double totalEmissions = 0.0;
        double todayEmissions = 0.0;
        List<ActivityLog> logs = List.of();
        String userContextSummary = "User is browsing CarbonTrack.";

        try {
            User currentUser = securityService.getCurrentUser();
            username = currentUser.getUsername();
            email = currentUser.getEmail();
            LocalDate today = LocalDate.now();
            Double todaySum = activityLogRepository.sumEmissionsByUserAndDateRange(currentUser.getId(), today, today);
            Double totalSum = activityLogRepository.sumTotalEmissionsByUserId(currentUser.getId());
            todayEmissions = todaySum != null ? todaySum : 0.0;
            totalEmissions = totalSum != null ? totalSum : 0.0;
            logs = activityLoggingService.getLogsForCurrentUser();
            if (logs == null) logs = List.of();

            if (logs.isEmpty()) {
                userContextSummary = String.format("User %s has 0 logged activities so far.", username);
            } else {
                userContextSummary = String.format(
                        "User %s has logged %d total activities. Today's Footprint: %.2f kg CO2e. Lifetime Carbon Footprint: %.2f kg CO2e.",
                        username, logs.size(), todayEmissions, totalEmissions);
            }
        } catch (Exception ignored) {
            // Unauthenticated visitor on public landing page — still provide helpful sustainability answers
        }

        String reply = geminiClientService.generateChatResponse(
                request.getMessage(),
                request.getHistory(),
                userContextSummary,
                username,
                email,
                totalEmissions,
                todayEmissions,
                logs
        );

        List<String> followUpSuggestions = List.of(
            "How can I cut my transport footprint by 20%?",
            "What diet changes save the most CO₂?",
            "How many trees do I need to plant to offset my CO₂?"
        );

        return ResponseEntity.ok(new ChatMessageResponse(reply, followUpSuggestions));
    }

    @GetMapping("/suggestions")
    public ResponseEntity<List<String>> getSuggestions() {
        return ResponseEntity.ok(List.of(
            "I travelled 30 km by car today. How can I reduce emissions?",
            "What is my total carbon emission footprint so far?",
            "Give me 3 easy ways to lower my home electricity bill.",
            "How many trees do I need to plant to offset 50 kg of CO₂?"
        ));
    }
}
