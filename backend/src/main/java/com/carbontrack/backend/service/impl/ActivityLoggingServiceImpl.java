package com.carbontrack.backend.service.impl;

import com.carbontrack.backend.dto.ActivityLogRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.exception.ResourceNotFoundException;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.EmissionFactorRepository;
import com.carbontrack.backend.service.ActivityLoggingService;
import com.carbontrack.backend.service.EmissionFactorResolver;
import com.carbontrack.backend.service.SecurityService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.context.ApplicationEventPublisher;
import com.carbontrack.backend.event.ActivityLoggedEvent;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ActivityLoggingServiceImpl implements ActivityLoggingService {

    private final ActivityLogRepository activityLogRepository;
    private final EmissionFactorRepository emissionFactorRepository;
    private final SecurityService securityService;
    private final ApplicationEventPublisher eventPublisher;
    private final com.carbontrack.backend.repository.AlertRepository alertRepository;
    private final com.carbontrack.backend.service.EmailService emailService;
    private final com.carbontrack.backend.service.GeminiClientService geminiClientService;

    public ActivityLoggingServiceImpl(ActivityLogRepository activityLogRepository,
            EmissionFactorRepository emissionFactorRepository,
            SecurityService securityService,
            ApplicationEventPublisher eventPublisher,
            com.carbontrack.backend.repository.AlertRepository alertRepository,
            com.carbontrack.backend.service.EmailService emailService,
            com.carbontrack.backend.service.GeminiClientService geminiClientService) {
        this.activityLogRepository = activityLogRepository;
        this.emissionFactorRepository = emissionFactorRepository;
        this.securityService = securityService;
        this.eventPublisher = eventPublisher;
        this.alertRepository = alertRepository;
        this.emailService = emailService;
        this.geminiClientService = geminiClientService;
    }

    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-daily'"),
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-weekly'"),
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-monthly'")
    })
    public ActivityLog logActivity(ActivityLogRequest request) {
        User currentUser = securityService.getCurrentUser();

        String category = request.getCategory().trim().toLowerCase(Locale.ROOT);
        String activityType = request.getActivityType().trim().toLowerCase(Locale.ROOT);
        String unit = request.getUnit().trim();
        double quantity = request.getQuantity();
        if (!Double.isFinite(quantity) || quantity < 0.0) {
            throw new IllegalArgumentException("Quantity must be a finite non-negative number");
        }

        double kgCo2ePerUnit = EmissionFactorResolver.resolveFactor(emissionFactorRepository, activityType, unit);

        // 2. Perform calculation
        double emissions = quantity * kgCo2ePerUnit;

        // 3. Populate entity and save
        ActivityLog log = new ActivityLog();
        log.setUserId(currentUser.getId());
        log.setCategory(category);
        log.setActivityType(activityType);
        log.setAmount(quantity);
        log.setUnit(unit);
        log.setCalculatedEmissions(emissions);
        log.setLogDate(request.getLogDate() != null ? request.getLogDate() : LocalDate.now());
        log.setNotes(request.getNotes());

        ActivityLog savedLog = activityLogRepository.save(log);

        try {
          String msg = String.format("🌱 Activity Logged: Recorded %.2f %s of %s (%.2f kg CO₂e).",
              quantity, unit, activityType, emissions);
          com.carbontrack.backend.entity.Alert logAlert = new com.carbontrack.backend.entity.Alert();
          logAlert.setUserId(currentUser.getId());
          logAlert.setAlertType("ACTIVITY_LOGGED");
          logAlert.setMessage(msg);
          logAlert.setIsRead(false);
          alertRepository.save(logAlert);

          if (currentUser.getEmail() != null && !currentUser.getEmail().isBlank()) {
              String lang = com.carbontrack.backend.service.EmailLocalizer.extractLanguage(currentUser);
              String langName = com.carbontrack.backend.service.EmailLocalizer.languageName(lang);
              String suggestion;
              if ("en".equals(lang) || geminiClientService.isLiveAiAvailable()) {
                  suggestion = geminiClientService.generateRecommendation(
                          "Give one concise 1-2 sentence practical tip in " + langName
                                  + " to reduce CO2e emissions for activity: " + request.getActivityType(),
                          request.getActivityType(),
                          currentUser.getUsername(),
                          currentUser.getEmail(),
                          emissions,
                          emissions,
                          List.of(savedLog)
                  );
              } else {
                  suggestion = com.carbontrack.backend.service.EmailLocalizer.forLang(lang).activityDefaultTip();
              }
              emailService.sendActivityInsightEmail(currentUser.getEmail(), currentUser.getUsername(), msg, suggestion, lang);
          }
        } catch (Exception e) {
          // ignore alert save exception
        }

        eventPublisher.publishEvent(new ActivityLoggedEvent(this, currentUser.getId(), savedLog.getId()));

        return savedLog;
    }

    @Override
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-daily'"),
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-weekly'"),
            @CacheEvict(value = "footprintAggregations", key = "#result.userId + '-monthly'")
    })
    public ActivityLog updateActivity(Long id, ActivityLogRequest request) {
        User currentUser = securityService.getCurrentUser();
        ActivityLog existing = activityLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activity log not found: " + id));
        if (!currentUser.getId().equals(existing.getUserId())) {
            throw new AccessDeniedException("You do not have permission to edit this activity log");
        }

        String category = request.getCategory().trim().toLowerCase(Locale.ROOT);
        String activityType = request.getActivityType().trim().toLowerCase(Locale.ROOT);
        String unit = request.getUnit().trim();
        double quantity = request.getQuantity();
        if (!Double.isFinite(quantity) || quantity < 0.0) {
            throw new IllegalArgumentException("Quantity must be a finite non-negative number");
        }
        double kgCo2ePerUnit = EmissionFactorResolver.resolveFactor(emissionFactorRepository, activityType, unit);
        double emissions = quantity * kgCo2ePerUnit;

        existing.setCategory(category);
        existing.setActivityType(activityType);
        existing.setAmount(quantity);
        existing.setUnit(unit);
        existing.setCalculatedEmissions(emissions);
        existing.setLogDate(request.getLogDate() != null ? request.getLogDate() : existing.getLogDate());
        existing.setNotes(request.getNotes());

        ActivityLog saved = activityLogRepository.save(existing);
        eventPublisher.publishEvent(new ActivityLoggedEvent(this, currentUser.getId(), saved.getId()));
        return saved;
    }

    @Override
    @Transactional
    @CacheEvict(value = "footprintAggregations", allEntries = true)
    public void deleteActivity(Long id) {
        User currentUser = securityService.getCurrentUser();
        ActivityLog existing = activityLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Activity log not found: " + id));
        if (!currentUser.getId().equals(existing.getUserId())) {
            throw new AccessDeniedException("You do not have permission to delete this activity log");
        }
        activityLogRepository.delete(existing);
        eventPublisher.publishEvent(new ActivityLoggedEvent(this, currentUser.getId(), id));
    }

    @Override
    public List<ActivityLog> getLogsForCurrentUser() {
        User currentUser = securityService.getCurrentUser();
        return activityLogRepository.findByUserIdOrderByIdDesc(currentUser.getId());
    }
}
