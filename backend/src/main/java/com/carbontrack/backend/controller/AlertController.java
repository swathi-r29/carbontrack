package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.AlertResponse;
import com.carbontrack.backend.dto.RecommendationDto;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.service.AlertService;
import com.carbontrack.backend.service.EmailService;
import com.carbontrack.backend.service.RecommendationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/alerts")
public class AlertController {

    private final AlertService alertService;
    private final EmailService emailService;
    private final com.carbontrack.backend.service.SecurityService securityService;
    private final RecommendationService recommendationService;
    private final ActivityLogRepository activityLogRepository;

    public AlertController(AlertService alertService,
                           EmailService emailService,
                           com.carbontrack.backend.service.SecurityService securityService,
                           RecommendationService recommendationService,
                           ActivityLogRepository activityLogRepository) {
        this.alertService = alertService;
        this.emailService = emailService;
        this.securityService = securityService;
        this.recommendationService = recommendationService;
        this.activityLogRepository = activityLogRepository;
    }

    @GetMapping
    public ResponseEntity<List<AlertResponse>> getAlerts() {
        return ResponseEntity.ok(alertService.getAlertsForCurrentUser());
    }

    @PostMapping("/test-email")
    public ResponseEntity<Map<String, Object>> sendTestEmail(@RequestHeader(value = "Accept-Language", required = false) String acceptLang) {
        com.carbontrack.backend.entity.User currentUser = securityService.getCurrentUser();
        String lang = resolveUserLang(currentUser, acceptLang);
        com.carbontrack.backend.service.EmailLocalizer.EmailCopy c = com.carbontrack.backend.service.EmailLocalizer.forLang(lang);
        EmailService.DeliveryResult result = emailService.sendTestEmailSync(
                currentUser.getEmail(),
                c.testSubject(),
                String.format(c.testBody(), currentUser.getUsername()),
                lang
        );
        Map<String, Object> body = Map.of(
                "sent", result.sent(),
                "provider", result.provider(),
                "message", result.message()
        );
        if (result.sent()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    @PostMapping("/send-suggestions-email")
    public ResponseEntity<Map<String, Object>> sendSuggestionsEmail(@RequestHeader(value = "Accept-Language", required = false) String acceptLang) {
        com.carbontrack.backend.entity.User currentUser = securityService.getCurrentUser();
        String lang = resolveUserLang(currentUser, acceptLang);
        List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(currentUser.getId());
        LocalDate today = LocalDate.now();
        double todayEmissions = 0.0;
        double totalEmissions = 0.0;
        for (ActivityLog l : logs) {
            double e = l.getCalculatedEmissions() != null ? l.getCalculatedEmissions() : 0.0;
            totalEmissions += e;
            if (today.equals(l.getLogDate())) {
                todayEmissions += e;
            }
        }
        List<String> tips = recommendationService.getPersonalisedRecommendations().stream()
                .map(RecommendationDto::getTip)
                .filter(t -> t != null && !t.isBlank())
                .limit(5)
                .toList();

        EmailService.DeliveryResult result = emailService.sendSuggestionsEmailSync(
                currentUser.getEmail(),
                currentUser.getUsername(),
                todayEmissions,
                totalEmissions,
                tips,
                lang
        );
        Map<String, Object> body = Map.of(
                "sent", result.sent(),
                "provider", result.provider(),
                "message", result.message()
        );
        if (result.sent()) {
            return ResponseEntity.ok(body);
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(body);
    }

    private String resolveUserLang(com.carbontrack.backend.entity.User user, String acceptLang) {
        if (acceptLang != null && !acceptLang.isBlank()) {
            String first = acceptLang.split(",")[0].trim();
            return com.carbontrack.backend.service.EmailLocalizer.normalize(first);
        }
        return com.carbontrack.backend.service.EmailLocalizer.extractLanguage(user);
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<AlertResponse> markAsRead(@PathVariable Long id) {
        return ResponseEntity.ok(alertService.markAsRead(id));
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> markAllAsRead() {
        alertService.markAllAsRead();
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteAlert(@PathVariable Long id) {
        alertService.deleteAlert(id);
        return ResponseEntity.noContent().build();
    }
}
