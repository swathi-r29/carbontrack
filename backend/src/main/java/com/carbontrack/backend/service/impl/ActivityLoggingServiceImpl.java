package com.carbontrack.backend.service.impl;

import com.carbontrack.backend.dto.ActivityLogRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.EmissionFactor;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.exception.ResourceNotFoundException;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.EmissionFactorRepository;
import com.carbontrack.backend.service.ActivityLoggingService;
import com.carbontrack.backend.service.SecurityService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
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

        double kgCo2ePerUnit = resolveKgCo2ePerUnit(request.getCategory(), request.getActivityType(), request.getUnit());

        // 2. Perform calculation
        double emissions = request.getQuantity() * kgCo2ePerUnit;

        // 3. Populate entity and save
        ActivityLog log = new ActivityLog();
        log.setUserId(currentUser.getId());
        log.setCategory(request.getCategory());
        log.setActivityType(request.getActivityType());
        log.setAmount(request.getQuantity());
        log.setUnit(request.getUnit());
        log.setCalculatedEmissions(emissions);
        log.setLogDate(request.getLogDate() != null ? request.getLogDate() : LocalDate.now());
        log.setNotes(request.getNotes());

        ActivityLog savedLog = activityLogRepository.save(log);

        try {
          String msg = String.format("🌱 Activity Logged: Recorded %.2f %s of %s (%.2f kg CO₂e).",
              request.getQuantity(), request.getUnit() != null ? request.getUnit() : "", request.getActivityType(), emissions);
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

        String category = request.getCategory().trim().toLowerCase();
        String activityType = request.getActivityType().trim().toLowerCase();
        String unit = request.getUnit().trim();
        double kgCo2ePerUnit = resolveKgCo2ePerUnit(category, activityType, unit);
        double emissions = request.getQuantity() * kgCo2ePerUnit;

        existing.setCategory(category);
        existing.setActivityType(activityType);
        existing.setAmount(request.getQuantity());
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

    private double resolveKgCo2ePerUnit(String category, String activityType, String unit) {
        EmissionFactor factor = emissionFactorRepository
                .findFirstByActivityTypeAndUnitOrderByEffectiveDateDesc(activityType, unit)
                .or(() -> emissionFactorRepository
                        .findFirstByActivityTypeOrderByEffectiveDateDesc(activityType))
                .orElse(null);

        if (factor != null && factor.getKgCo2ePerUnit() != null) {
            return factor.getKgCo2ePerUnit();
        }
        return getDefaultFactor(category, activityType);
    }

    private double getDefaultFactor(String category, String activityType) {
        if (activityType == null)
            return 1.0;
        String type = activityType.toLowerCase();
        switch (type) {
            case "beef":
                return 27.0;
            case "lamb":
            case "mutton":
                return 39.2;
            case "mutton_biryani":
            case "biryani":
            case "biriyani":
            case "prepared_mutton":
                return 6.8;
            case "chicken":
                return 6.9;
            case "kadai_chicken":
            case "chicken_curry":
            case "prepared_chicken":
                return 4.0;
            case "pork":
                return 7.6;
            case "fish":
                return 6.1;
            case "dairy":
                return 3.2;
            case "eggs":
                return 4.8;
            case "vegetables":
                return 2.0;
            case "pulao":
            case "kashmiri_pulao":
                return 1.8;
            case "baby_corn":
                return 1.9;
            case "fruit":
                return 1.1;
            case "water_bottle":
                return 0.09;
            case "beverages":
                return 0.20;
            case "coffee":
                return 0.28;
            case "car_petrol":
                return 0.18;
            case "car_diesel":
                return 0.165;
            case "car_electric":
                return 0.053;
            case "car_hybrid":
                return 0.11;
            case "bus":
                return 0.089;
            case "train":
                return 0.041;
            case "subway":
                return 0.028;
            case "flight_short":
                return 0.255;
            case "flight_long":
                return 0.195;
            case "electricity_grid":
            case "grid":
                return 0.233;
            case "electricity_solar":
            case "solar":
                return 0.041;
            case "natural_gas":
                return 0.203;
            case "clothing_new":
                return 10.0;
            case "clothing_second":
                return 0.5;
            case "smartphone":
                return 70.0;
            case "laptop":
                return 300.0;
            default:
                return 1.0;
        }
    }
}
