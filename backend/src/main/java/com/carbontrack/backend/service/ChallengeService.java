package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.ChallengeResponse;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.Challenge;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.entity.UserChallenge;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.AlertRepository;
import com.carbontrack.backend.repository.ChallengeRepository;
import com.carbontrack.backend.repository.UserChallengeRepository;
import com.carbontrack.backend.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ChallengeService {

    private static final Logger log = LoggerFactory.getLogger(ChallengeService.class);

    private final ChallengeRepository     challengeRepository;
    private final UserChallengeRepository userChallengeRepository;
    private final ActivityLogRepository   activityLogRepository;
    private final SecurityService         securityService;
    private final AlertRepository         alertRepository;
    private final UserRepository          userRepository;
    private final EmailService            emailService;

    public ChallengeService(ChallengeRepository challengeRepository,
                            UserChallengeRepository userChallengeRepository,
                            ActivityLogRepository activityLogRepository,
                            SecurityService securityService,
                            AlertRepository alertRepository,
                            UserRepository userRepository,
                            EmailService emailService) {
        this.challengeRepository     = challengeRepository;
        this.userChallengeRepository = userChallengeRepository;
        this.activityLogRepository   = activityLogRepository;
        this.securityService         = securityService;
        this.alertRepository         = alertRepository;
        this.userRepository          = userRepository;
        this.emailService            = emailService;
    }

    private User currentUser() {
        return securityService.getCurrentUser();
    }

    private Long currentUserOrgId(User user) {
        return (user != null && user.getOrganisation() != null) ? user.getOrganisation().getId() : null;
    }

    private boolean isVisibleToOrg(Challenge challenge, Long userOrgId) {
        return challenge.getOrganisationId() == null
                || (userOrgId != null && userOrgId.equals(challenge.getOrganisationId()));
    }

    private boolean matchesCategory(String challengeCategory, String logCategory) {
        if (challengeCategory == null || challengeCategory.isBlank() || "all".equalsIgnoreCase(challengeCategory.trim())) {
            return true;
        }
        String cc = challengeCategory.toLowerCase(Locale.ROOT).trim();
        String lc = logCategory == null ? "" : logCategory.toLowerCase(Locale.ROOT).trim();
        if (cc.contains("energy") || cc.contains("electric")) {
            return "electricity".equals(lc) || "energy".equals(lc);
        }
        return lc.equals(cc);
    }

    private ChallengeResponse toResponse(Challenge c, UserChallenge uc, double liveProgress, String liveStatus) {
        ChallengeResponse r = new ChallengeResponse();
        r.setId(c.getId());
        r.setTitle(c.getTitle());
        r.setDescription(c.getDescription());
        r.setCategory(c.getCategory());
        r.setMetricType(c.getMetricType());
        r.setTargetValue(c.getTargetValue());
        r.setXpReward(c.getXpReward());
        r.setIconKey(c.getIconKey());
        r.setPeriod(c.getPeriod());

        if (uc == null) {
            r.setStatus("NOT_JOINED");
            r.setProgressValue(0.0);
            r.setProgressPct(0.0);
        } else {
            r.setStatus(liveStatus);
            r.setProgressValue(liveProgress);
            r.setJoinedAt(uc.getJoinedAt() != null ? uc.getJoinedAt().toString() : null);
            r.setCompletedAt(uc.getCompletedAt() != null ? uc.getCompletedAt().toString() : null);
            r.setProgressPct("COMPLETED".equals(liveStatus) ? 100.0 : computeProgressPct(c, liveProgress));
        }
        return r;
    }

    private double computeProgressPct(Challenge c, double progressValue) {
        String metric = c.getMetricType();
        double target = c.getTargetValue() != null ? c.getTargetValue() : 0.0;
        if (target <= 0) return 100.0;

        if ("LOG_DAYS".equals(metric) || "LOG_ENTRIES".equals(metric)) {
            return Math.min(100.0, (progressValue / target) * 100.0);
        }
        double remaining = target - progressValue;
        return Math.max(0.0, Math.min(100.0, (remaining / target) * 100.0));
    }

    /**
     * Evaluate all active (non-completed) joined challenges for a user and
     * persist updates. COMPLETED challenges are never reverted on period reset.
     */
    @Transactional
    public void evaluateUserChallenges(Long userId) {
        LocalDate today = LocalDate.now();
        List<UserChallenge> allJoined = userChallengeRepository.findByUserId(userId);
        List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(userId);

        for (UserChallenge uc : allJoined) {
            if ("COMPLETED".equals(uc.getStatus())) {
                continue; // Preserve earned completions & prevent duplicate XP/emails
            }
            try {
                evaluateSingleChallenge(uc, logs, today);
                userChallengeRepository.save(uc);
            } catch (Exception e) {
                log.warn("Failed to evaluate challenge {} for user {}: {}",
                        uc.getChallenge().getId(), userId, e.getMessage());
            }
        }
    }

    private void evaluateSingleChallenge(UserChallenge uc, List<ActivityLog> logs, LocalDate today) {
        Challenge challenge = uc.getChallenge();
        double progress = computeProgress(challenge, logs, today);
        uc.setProgressValue(progress);

        if (isChallengeComplete(challenge, progress, logs, today)) {
            uc.setStatus("COMPLETED");
            uc.setCompletedAt(today);
            log.info("User {} completed challenge '{}'", uc.getUserId(), challenge.getTitle());
            notifyChallengeCompleted(uc.getUserId(), challenge);
        }
    }

    @org.springframework.context.event.EventListener
    @Transactional
    public void handleActivityLogged(com.carbontrack.backend.event.ActivityLoggedEvent event) {
        if (event.getUserId() == null) return;
        log.info("ActivityLoggedEvent received for user {}, dynamic challenge evaluation running...", event.getUserId());
        evaluateUserChallenges(event.getUserId());
    }

    /* ── Public API (GET endpoints are strictly read-only) ────── */

    @Transactional(readOnly = true)
    public List<ChallengeResponse> getAllChallengesForUser() {
        User currentUser = currentUser();
        Long userId = currentUser.getId();
        Long userOrgId = currentUserOrgId(currentUser);
        LocalDate today = LocalDate.now();

        List<Challenge> visible = challengeRepository.findAll().stream()
                .filter(c -> isVisibleToOrg(c, userOrgId))
                .toList();
        List<UserChallenge> joined = userChallengeRepository.findByUserId(userId);
        List<ActivityLog> logs = joined.isEmpty() ? List.of() : activityLogRepository.findByUserIdOrderByIdDesc(userId);

        return visible.stream().map(c -> {
            UserChallenge uc = joined.stream()
                    .filter(u -> u.getChallenge().getId().equals(c.getId()))
                    .findFirst().orElse(null);
            if (uc == null) {
                return toResponse(c, null, 0.0, "NOT_JOINED");
            }
            if ("COMPLETED".equals(uc.getStatus())) {
                return toResponse(c, uc, uc.getProgressValue() != null ? uc.getProgressValue() : 0.0, "COMPLETED");
            }
            double liveProgress = computeProgress(c, logs, today);
            return toResponse(c, uc, liveProgress, uc.getStatus());
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<ChallengeResponse> getMyJoinedChallenges() {
        User currentUser = currentUser();
        Long userId = currentUser.getId();
        Long userOrgId = currentUserOrgId(currentUser);
        LocalDate today = LocalDate.now();

        List<UserChallenge> joined = userChallengeRepository.findByUserId(userId).stream()
                .filter(uc -> isVisibleToOrg(uc.getChallenge(), userOrgId))
                .toList();
        List<ActivityLog> logs = joined.isEmpty() ? List.of() : activityLogRepository.findByUserIdOrderByIdDesc(userId);

        return joined.stream().map(uc -> {
            Challenge c = uc.getChallenge();
            if ("COMPLETED".equals(uc.getStatus())) {
                return toResponse(c, uc, uc.getProgressValue() != null ? uc.getProgressValue() : 0.0, "COMPLETED");
            }
            double liveProgress = computeProgress(c, logs, today);
            return toResponse(c, uc, liveProgress, uc.getStatus());
        }).collect(Collectors.toList());
    }

    /** Join a challenge. Idempotent — joining twice never creates duplicates. */
    @Transactional
    public ChallengeResponse joinChallenge(Long challengeId) {
        User currentUser = currentUser();
        Long userId = currentUser.getId();
        Challenge challenge = challengeRepository.findById(challengeId)
                .orElseThrow(() -> new IllegalArgumentException("Challenge not found: " + challengeId));

        if (!isVisibleToOrg(challenge, currentUserOrgId(currentUser))) {
            throw new AccessDeniedException("Access denied to this organisation challenge");
        }

        Optional<UserChallenge> existing = userChallengeRepository
                .findByUserIdAndChallenge_Id(userId, challengeId);
        if (existing.isPresent()) {
            UserChallenge uc = existing.get();
            return toResponse(challenge, uc, uc.getProgressValue() != null ? uc.getProgressValue() : 0.0, uc.getStatus());
        }

        LocalDate today = LocalDate.now();
        List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(userId);

        UserChallenge uc = new UserChallenge();
        uc.setUserId(userId);
        uc.setChallenge(challenge);
        uc.setStatus("IN_PROGRESS");
        uc.setJoinedAt(today);
        evaluateSingleChallenge(uc, logs, today);

        try {
            uc = userChallengeRepository.save(uc);
        } catch (DataIntegrityViolationException ex) {
            UserChallenge concurrent = userChallengeRepository
                    .findByUserIdAndChallenge_Id(userId, challengeId)
                    .orElseThrow(() -> ex);
            return toResponse(challenge, concurrent,
                    concurrent.getProgressValue() != null ? concurrent.getProgressValue() : 0.0,
                    concurrent.getStatus());
        }
        return toResponse(challenge, uc, uc.getProgressValue() != null ? uc.getProgressValue() : 0.0, uc.getStatus());
    }

    /* ── Scheduled evaluation ──────────────────────────────────── */

    @Scheduled(fixedDelay = 300_000)
    @Transactional
    public void evaluateAllActiveUserChallenges() {
        LocalDate today = LocalDate.now();
        List<UserChallenge> active = userChallengeRepository.findAll().stream()
                .filter(uc -> "IN_PROGRESS".equals(uc.getStatus()))
                .collect(Collectors.toList());

        log.debug("Challenge evaluation: {} active user challenges", active.size());

        for (UserChallenge uc : active) {
            try {
                List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(uc.getUserId());
                evaluateSingleChallenge(uc, logs, today);
                userChallengeRepository.save(uc);
            } catch (Exception e) {
                log.warn("Failed to evaluate challenge {} for user {}: {}",
                        uc.getChallenge().getId(), uc.getUserId(), e.getMessage());
            }
        }
    }

    /* ── Period window & progress computation ──────────────────── */

    private LocalDate periodStart(Challenge c, LocalDate today) {
        String period = c.getPeriod() == null ? "weekly" : c.getPeriod().trim().toLowerCase(Locale.ROOT);
        return switch (period) {
            case "daily" -> today;
            case "monthly" -> today.withDayOfMonth(1);
            case "one_time" -> null; // all-time
            default -> today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        };
    }

    private boolean isPeriodEnding(Challenge c, LocalDate today) {
        String period = c.getPeriod() == null ? "weekly" : c.getPeriod().trim().toLowerCase(Locale.ROOT);
        return switch (period) {
            case "daily" -> true;
            case "monthly" -> today.getDayOfMonth() == today.lengthOfMonth();
            case "one_time" -> true;
            default -> today.getDayOfWeek() == DayOfWeek.SUNDAY || today.getDayOfWeek() == DayOfWeek.SATURDAY;
        };
    }

    private boolean inPeriod(ActivityLog logEntry, LocalDate start, LocalDate end) {
        if (logEntry.getLogDate() == null) return false;
        if (start != null && logEntry.getLogDate().isBefore(start)) return false;
        return !logEntry.getLogDate().isAfter(end);
    }

    double computeProgress(Challenge c, List<ActivityLog> logs, LocalDate today) {
        LocalDate start = periodStart(c, today);
        String cat = c.getCategory();
        String metric = c.getMetricType() == null ? "" : c.getMetricType();

        return switch (metric) {
            case "STAY_UNDER", "REDUCE_EMISSIONS" -> logs.stream()
                    .filter(l -> inPeriod(l, start, today))
                    .filter(l -> matchesCategory(cat, l.getCategory()))
                    .mapToDouble(l -> l.getCalculatedEmissions() == null ? 0.0 : l.getCalculatedEmissions())
                    .sum();
            case "LOG_DAYS" -> (double) logs.stream()
                    .filter(l -> inPeriod(l, start, today))
                    .filter(l -> matchesCategory(cat, l.getCategory()))
                    .map(ActivityLog::getLogDate)
                    .distinct()
                    .count();
            case "LOG_ENTRIES" -> (double) logs.stream()
                    .filter(l -> inPeriod(l, start, today))
                    .filter(l -> matchesCategory(cat, l.getCategory()))
                    .count();
            default -> 0.0;
        };
    }

    private void notifyChallengeCompleted(Long userId, Challenge challenge) {
        try {
            String marker = "'" + challenge.getTitle() + "'";
            boolean alreadyNotified = alertRepository.findByUserId(userId).stream()
                    .anyMatch(a -> "CHALLENGE_COMPLETED".equals(a.getAlertType())
                            && a.getMessage() != null && a.getMessage().contains(marker));
            if (alreadyNotified) {
                return;
            }
            int xp = challenge.getXpReward() != null ? challenge.getXpReward() : 0;
            String msg = String.format("Challenge Completed! You finished '%s' and earned %d XP on CarbonTrack.",
                    challenge.getTitle(), xp);
            com.carbontrack.backend.entity.Alert alert = new com.carbontrack.backend.entity.Alert();
            alert.setUserId(userId);
            alert.setAlertType("CHALLENGE_COMPLETED");
            alert.setMessage(msg);
            alert.setIsRead(false);
            alertRepository.save(alert);
            userRepository.findById(userId).ifPresent(user -> {
                String lang = EmailLocalizer.extractLanguage(user);
                EmailLocalizer.EmailCopy c = EmailLocalizer.forLang(lang);
                String locSubject = String.format(c.challengeSubject(), challenge.getTitle());
                String locBody = String.format(c.challengeBody(), challenge.getTitle(), xp);
                emailService.sendNotificationAlertEmail(user.getEmail(), locSubject, locBody, lang);
            });
        } catch (Exception e) {
            log.warn("Failed to notify challenge completion for user {}: {}", userId, e.getMessage());
        }
    }

    boolean isChallengeComplete(Challenge c, double progressValue, List<ActivityLog> logs, LocalDate today) {
        double target = c.getTargetValue() != null ? c.getTargetValue() : 0.0;
        String metric = c.getMetricType() == null ? "" : c.getMetricType();

        return switch (metric) {
            case "STAY_UNDER", "REDUCE_EMISSIONS" -> {
                LocalDate start = periodStart(c, today);
                // Require at least one logged activity in any category during the period so
                // zero-spending challenges (e.g. Shopping Detox) complete legitimately while
                // inactive accounts cannot earn rewards.
                boolean hasAnyActivityInPeriod = logs.stream().anyMatch(l -> inPeriod(l, start, today));
                yield hasAnyActivityInPeriod && progressValue <= target && isPeriodEnding(c, today);
            }
            case "LOG_DAYS", "LOG_ENTRIES" ->
                    target > 0 && progressValue >= target;
            default -> false;
        };
    }
}
