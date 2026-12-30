package com.carbontrack.backend.service.impl;

import com.carbontrack.backend.dto.ActivityAggregationDto;
import com.carbontrack.backend.dto.RecommendationDto;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.service.EmailLocalizer;
import com.carbontrack.backend.service.GeminiClientService;
import com.carbontrack.backend.service.RecommendationService;
import com.carbontrack.backend.service.SecurityService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class RecommendationServiceImpl implements RecommendationService {

    private final ActivityLogRepository activityLogRepository;
    private final SecurityService securityService;
    private final GeminiClientService geminiClientService;

    public RecommendationServiceImpl(ActivityLogRepository activityLogRepository,
                                     SecurityService securityService,
                                     GeminiClientService geminiClientService) {
        this.activityLogRepository = activityLogRepository;
        this.securityService = securityService;
        this.geminiClientService = geminiClientService;
    }

    @Override
    public List<RecommendationDto> getPersonalisedRecommendations() {
        return getPersonalisedRecommendations(null);
    }

    @Override
    public List<RecommendationDto> getPersonalisedRecommendations(String requestedLanguage) {
        User currentUser = securityService.getCurrentUser();
        Long userId = currentUser.getId();
        String lang = (requestedLanguage != null && !requestedLanguage.isBlank())
                ? EmailLocalizer.normalize(requestedLanguage)
                : EmailLocalizer.extractLanguage(currentUser);
        String langName = EmailLocalizer.languageName(lang);

        LocalDate today = LocalDate.now();
        LocalDate startDate = today.minusDays(30);
        LocalDate prevStart = startDate.minusDays(30);
        LocalDate prevEnd = startDate.minusDays(1);

        double current30Total = safeDouble(activityLogRepository.sumEmissionsByUserAndDateRange(userId, startDate, today));
        double previous30Total = safeDouble(activityLogRepository.sumEmissionsByUserAndDateRange(userId, prevStart, prevEnd));
        String trendSummary = buildTrendSummary(current30Total, previous30Total);

        // Fetch top emitting activities (fetch extra so case-duplicates & zero emitters don't crowd out real emitters)
        List<ActivityAggregationDto> rawActivities = activityLogRepository.findTopEmissionsByActivityType(
                userId, startDate, PageRequest.of(0, 10)
        );

        // Normalize and deduplicate activity types (case/whitespace insensitive)
        Map<String, Double> dedupedByActivity = new LinkedHashMap<>();
        if (rawActivities != null) {
            for (ActivityAggregationDto activity : rawActivities) {
                if (activity == null || activity.getActivityType() == null || activity.getActivityType().isBlank()) {
                    continue;
                }
                String key = activity.getActivityType().trim().toLowerCase(Locale.ROOT);
                double emissions = safeDouble(activity.getTotalEmissions());
                if (emissions <= 0.0) {
                    continue;
                }
                dedupedByActivity.merge(key, emissions, Double::sum);
            }
        }

        List<Map.Entry<String, Double>> topEntries = dedupedByActivity.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(5)
                .toList();

        List<RecommendationDto> recommendations = new ArrayList<>();
        Set<String> seenTips = new LinkedHashSet<>();

        for (Map.Entry<String, Double> entry : topEntries) {
            String activityType = entry.getKey();
            double activityEmissions = entry.getValue();

            String prompt = String.format(Locale.ROOT,
                    "You are a sustainability expert. Respond in %s. "
                            + "The user has emitted %.2f kg of CO2e in the last 30 days from the activity '%s'. "
                            + "Overall 30-day trend: %s. "
                            + "Provide a concise, actionable, and encouraging tip (2 to 3 sentences) tailored specifically to reducing '%s' next week. "
                            + "Do not use quotes or introductory text, just provide the tip directly.",
                    langName, activityEmissions, activityType, trendSummary, activityType
            );

            // Pass raw activityType (not full prompt) so fallback matching stays strictly relevant
            GeminiClientService.AiGenerationResult result =
                    geminiClientService.generateRecommendationResult(prompt, activityType);

            String tipText = result != null && result.text() != null ? result.text().trim() : "";
            String source = (result != null && result.fromGemini() && !tipText.isBlank())
                    ? "GEMINI"
                    : "FALLBACK";

            if (tipText.isBlank()) {
                source = "FALLBACK";
            }

            // Avoid duplicate recommendation text across cards
            String normalizedTip = tipText.toLowerCase(Locale.ROOT);
            if (!normalizedTip.isEmpty() && !seenTips.add(normalizedTip)) {
                continue;
            }

            recommendations.add(new RecommendationDto(
                    activityType,
                    tipText,
                    activityEmissions,
                    source,
                    lang
            ));
        }

        if (recommendations.isEmpty()) {
            recommendations.add(new RecommendationDto(
                    "general",
                    "Start logging your activities to receive personalized AI recommendations!",
                    0.0,
                    "EMPTY_HISTORY",
                    lang
            ));
        }

        return recommendations;
    }

    private double safeDouble(Double value) {
        return (value != null && Double.isFinite(value)) ? value : 0.0;
    }

    private String buildTrendSummary(double current30, double previous30) {
        if (previous30 <= 0.0) {
            return current30 > 0.0
                    ? String.format(Locale.ROOT, "%.2f kg CO2e recorded in the last 30 days (no prior 30-day baseline)", current30)
                    : "no emissions recorded yet";
        }
        double deltaPct = ((current30 - previous30) / previous30) * 100.0;
        if (Math.abs(deltaPct) < 1.0) {
            return String.format(Locale.ROOT, "steady vs prior 30 days (%.2f kg vs %.2f kg CO2e)", current30, previous30);
        }
        String direction = deltaPct > 0 ? "up" : "down";
        return String.format(Locale.ROOT, "%s %.1f%% vs prior 30 days (%.2f kg vs %.2f kg CO2e)",
                direction, Math.abs(deltaPct), current30, previous30);
    }
}
