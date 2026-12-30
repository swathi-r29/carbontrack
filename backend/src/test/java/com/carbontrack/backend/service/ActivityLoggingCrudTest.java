package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.ActivityLogRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.EmissionFactor;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.event.ActivityLoggedEvent;
import com.carbontrack.backend.exception.ResourceNotFoundException;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.AlertRepository;
import com.carbontrack.backend.repository.EmissionFactorRepository;
import com.carbontrack.backend.service.impl.ActivityLoggingServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ActivityLoggingCrudTest {

    private ActivityLogRepository activityRepo;
    private EmissionFactorRepository factorRepo;
    private SecurityService securityService;
    private ApplicationEventPublisher publisher;
    private ActivityLoggingServiceImpl service;
    private User owner;
    private User attacker;

    @BeforeEach
    void setUp() {
        activityRepo = mock(ActivityLogRepository.class);
        factorRepo = mock(EmissionFactorRepository.class);
        securityService = mock(SecurityService.class);
        publisher = mock(ApplicationEventPublisher.class);
        service = new ActivityLoggingServiceImpl(
                activityRepo,
                factorRepo,
                securityService,
                publisher,
                mock(AlertRepository.class),
                mock(EmailService.class),
                mock(GeminiClientService.class)
        );
        owner = new User();
        owner.setId(1L);
        attacker = new User();
        attacker.setId(2L);
    }

    private ActivityLog sampleLog(Long id, Long userId) {
        ActivityLog log = new ActivityLog();
        log.setId(id);
        log.setUserId(userId);
        log.setCategory("transport");
        log.setActivityType("car_petrol");
        log.setAmount(10.0);
        log.setUnit("km");
        log.setCalculatedEmissions(1.8);
        log.setLogDate(LocalDate.of(2026, 12, 20));
        return log;
    }

    private ActivityLogRequest sampleRequest(double qty, String type, String unit) {
        ActivityLogRequest req = new ActivityLogRequest("transport", type, qty, unit, LocalDate.of(2026, 12, 21));
        req.setNotes("updated commute");
        return req;
    }

    @Test
    void updateOwnActivityRecalculatesEmissionsAndPublishesEvent() {
        ActivityLog existing = sampleLog(50L, 1L);
        EmissionFactor factor = new EmissionFactor();
        factor.setKgCo2ePerUnit(0.089);

        when(securityService.getCurrentUser()).thenReturn(owner);
        when(activityRepo.findById(50L)).thenReturn(Optional.of(existing));
        when(factorRepo.findFirstByActivityTypeIgnoreCaseAndUnitIgnoreCaseOrderByEffectiveDateDesc("bus", "km"))
                .thenReturn(Optional.of(factor));
        when(activityRepo.save(any(ActivityLog.class))).thenAnswer(inv -> inv.getArgument(0));

        ActivityLog updated = service.updateActivity(50L, sampleRequest(20.0, "bus", "km"));

        assertEquals("bus", updated.getActivityType());
        assertEquals(20.0, updated.getAmount());
        assertEquals(1.78, updated.getCalculatedEmissions(), 0.0001);
        assertEquals("updated commute", updated.getNotes());
        verify(publisher).publishEvent(any(ActivityLoggedEvent.class));
    }

    @Test
    void updateOtherUsersActivityThrowsForbiddenWithoutSaving() {
        when(securityService.getCurrentUser()).thenReturn(attacker);
        when(activityRepo.findById(50L)).thenReturn(Optional.of(sampleLog(50L, 1L)));

        assertThrows(AccessDeniedException.class,
                () -> service.updateActivity(50L, sampleRequest(5.0, "bus", "km")));
        verify(activityRepo, never()).save(any());
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void updateMissingActivityThrowsNotFound() {
        when(securityService.getCurrentUser()).thenReturn(owner);
        when(activityRepo.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.updateActivity(999L, sampleRequest(5.0, "bus", "km")));
    }

    @Test
    void deleteOwnActivityRemovesRowAndPublishesEvent() {
        ActivityLog existing = sampleLog(50L, 1L);
        when(securityService.getCurrentUser()).thenReturn(owner);
        when(activityRepo.findById(50L)).thenReturn(Optional.of(existing));

        service.deleteActivity(50L);

        verify(activityRepo).delete(existing);
        verify(publisher).publishEvent(any(ActivityLoggedEvent.class));
    }

    @Test
    void deleteOtherUsersActivityThrowsForbiddenWithoutDeleting() {
        when(securityService.getCurrentUser()).thenReturn(attacker);
        when(activityRepo.findById(50L)).thenReturn(Optional.of(sampleLog(50L, 1L)));

        assertThrows(AccessDeniedException.class, () -> service.deleteActivity(50L));
        verify(activityRepo, never()).delete(any());
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void deleteMissingActivityThrowsNotFound() {
        when(securityService.getCurrentUser()).thenReturn(owner);
        when(activityRepo.findById(999L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.deleteActivity(999L));
    }
}
