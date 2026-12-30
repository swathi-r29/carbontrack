package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.Badge;
import com.carbontrack.backend.entity.Goal;
import com.carbontrack.backend.entity.UserBadge;
import com.carbontrack.backend.entity.Alert;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.BadgeRepository;
import com.carbontrack.backend.repository.GoalRepository;
import com.carbontrack.backend.repository.UserBadgeRepository;
import com.carbontrack.backend.repository.AlertRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.annotation.Propagation;
import com.carbontrack.backend.event.GoalAchievedEvent;
import com.carbontrack.backend.event.ActivityLoggedEvent;

import java.time.LocalDate;
import java.util.List;

@Service
public class GoalEvaluationService {

    private static final Logger log = LoggerFactory.getLogger(GoalEvaluationService.class);

    private final GoalRepository goalRepository;
    private final ActivityLogRepository activityLogRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final AlertRepository alertRepository;
    private final com.carbontrack.backend.repository.UserRepository userRepository;
    private final com.carbontrack.backend.service.EmailService emailService;

    public GoalEvaluationService(GoalRepository goalRepository,
                                 ActivityLogRepository activityLogRepository,
                                 ApplicationEventPublisher eventPublisher,
                                 AlertRepository alertRepository,
                                 com.carbontrack.backend.repository.UserRepository userRepository,
                                 com.carbontrack.backend.service.EmailService emailService) {
        this.goalRepository = goalRepository;
        this.activityLogRepository = activityLogRepository;
        this.eventPublisher = eventPublisher;
        this.alertRepository = alertRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
    }

    // Run every 5 minutes (also triggered immediately on ActivityLoggedEvent)
    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void evaluateCompletedGoals() {
        log.info("Running goal evaluation and trajectory check...");
        evaluateGoalsList(goalRepository.findAll());
    }

    private void createAlertIfMissing(Long userId, String alertType, String goalTitle, String message, Double triggerValue) {
        java.time.LocalDateTime cutoff = java.time.LocalDateTime.now().minusHours(24);
        String goalMarker = goalTitle != null ? "'" + goalTitle + "'" : "";
        boolean exists = alertRepository
                .findByUserIdAndAlertTypeAndCreatedAtAfter(userId, alertType, cutoff)
                .stream()
                .anyMatch(a -> goalMarker.isEmpty()
                        ? message.equals(a.getMessage())
                        : (a.getMessage() != null && a.getMessage().contains(goalMarker)));
        if (!exists) {
            Alert alert = new Alert();
            alert.setUserId(userId);
            alert.setAlertType(alertType);
            alert.setMessage(message);
            alert.setTriggerValue(triggerValue);
            alert.setIsRead(false);
            alertRepository.save(alert);
            log.info("Saved alert: {} for user {}", alertType, userId);

            userRepository.findById(userId).ifPresent(user -> {
                String subject = alertType.replace("_", " ");
                String lang = EmailLocalizer.extractLanguage(user);
                log.info("📧 Triggering email alert to user '{}' ({}) [{}] lang={}", user.getUsername(), user.getEmail(), subject, lang);
                try {
                    emailService.sendNotificationAlertEmail(user.getEmail(), subject, message, lang);
                } catch (Exception e) {
                    log.error("Failed to send email alert to {}: {}", user.getEmail(), e.getMessage());
                }
            });
        }
    }

    private double computeCurrentKg(Goal g) {
        if (g.getStartDate() == null || g.getEndDate() == null) return 0.0;

        Double result;
        String cat = g.getCategory() != null ? g.getCategory().toLowerCase().trim() : "";
        if ("all".equals(cat)) {
            result = activityLogRepository.sumEmissionsByUserAndDateRange(
                    g.getUserId(), g.getStartDate(), g.getEndDate());
        } else if (cat.contains("energy") || cat.contains("electric")) {
            Double val1 = activityLogRepository.sumEmissionsByUserCategoryAndDateRange(
                    g.getUserId(), "electricity", g.getStartDate(), g.getEndDate());
            Double val2 = activityLogRepository.sumEmissionsByUserCategoryAndDateRange(
                    g.getUserId(), "energy", g.getStartDate(), g.getEndDate());
            result = (val1 != null ? val1 : 0.0) + (val2 != null ? val2 : 0.0);
        } else {
            result = activityLogRepository.sumEmissionsByUserCategoryAndDateRange(
                    g.getUserId(), g.getCategory(), g.getStartDate(), g.getEndDate());
        }
        return result != null ? result : 0.0;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void handleActivityLogged(ActivityLoggedEvent event) {
        try {
            log.info("Activity logged event received for user {}. Triggering real-time goal evaluation...", event.getUserId());
            if (event.getUserId() != null) {
                List<Goal> userGoals = goalRepository.findByUserId(event.getUserId());
                evaluateGoalsList(userGoals);
            }
        } catch (Exception e) {
            log.error("Error evaluating goals for user {}: {}", event.getUserId(), e.getMessage(), e);
        }
    }

    private void evaluateGoalsList(List<Goal> goals) {
        LocalDate today = LocalDate.now();
        for (Goal g : goals) {
            try {
                if (isOrganisationGoal(g)) continue;
                double currentKg = computeCurrentKg(g);
                g.setCurrentKg(currentKg);

                if ("ACTIVE".equals(g.getStatus()) && g.getStartDate() != null && g.getEndDate() != null
                        && g.getStartDate().isBefore(today.plusDays(1))) {

                    long elapsedDays = java.time.temporal.ChronoUnit.DAYS.between(g.getStartDate(), today) + 1;
                    long totalDays   = java.time.temporal.ChronoUnit.DAYS.between(g.getStartDate(), g.getEndDate()) + 1;

                    if (elapsedDays > 0 && g.getTargetKg() != null && g.getTargetKg() > 0) {
                        double dailyAverage  = currentKg / elapsedDays;
                        double projectedFinal = dailyAverage * totalDays;
                        double usagePct      = (currentKg / g.getTargetKg()) * 100.0;

                        if (currentKg > g.getTargetKg()) {
                            createAlertIfMissing(g.getUserId(), "THRESHOLD_BREACH", g.getTitle(),
                                String.format("🚨 Threshold breached! Your emissions for '%s' are at %.2f kg CO₂e, exceeding your target of %.2f kg.",
                                    g.getTitle(), currentKg, g.getTargetKg()), currentKg);
                        } else if (usagePct >= 80.0) {
                            createAlertIfMissing(g.getUserId(), "GOAL_WARNING", g.getTitle(),
                                String.format("⚠️ Watch out! You've used %.1f%% of your '%s' goal (%.2f / %.2f kg CO₂e). You have %.2f kg remaining.",
                                    usagePct, g.getTitle(), currentKg, g.getTargetKg(), g.getTargetKg() - currentKg), currentKg);
                        } else if (projectedFinal > g.getTargetKg()) {
                            createAlertIfMissing(g.getUserId(), "GOAL_OFF_TRACK", g.getTitle(),
                                String.format("📈 Goal '%s' is off-track! At your current pace you are projected to reach %.2f kg (Target: %.2f kg).",
                                    g.getTitle(), projectedFinal, g.getTargetKg()), projectedFinal);
                        }
                    }
                }

                // Finalize only AFTER endDate has fully passed (endDate < today).
                if ("ACTIVE".equals(g.getStatus()) && g.getEndDate() != null
                        && g.getEndDate().isBefore(today)) {
                    if (g.getTargetKg() != null && g.getTargetKg() > 0 && currentKg <= g.getTargetKg()) {
                        g.setStatus("ACHIEVED");
                        log.info("Goal {} achieved by user {}", g.getId(), g.getUserId());
                        eventPublisher.publishEvent(new GoalAchievedEvent(this, g.getUserId(), g.getId()));
                    } else {
                        g.setStatus("MISSED");
                        log.info("Goal {} missed by user {}", g.getId(), g.getUserId());
                    }
                    goalRepository.save(g);
                }
            } catch (Exception e) {
                log.error("Error evaluating goal id {}: {}", g.getId(), e.getMessage());
            }
        }
    }

    private boolean isOrganisationGoal(Goal goal) {
        if (Boolean.TRUE.equals(goal.getOrganisationManaged())) return true;
        return userRepository.findById(goal.getUserId())
                .map(user -> "ORG_ADMIN".equalsIgnoreCase(user.getRole()))
                .orElse(false);
    }
}
