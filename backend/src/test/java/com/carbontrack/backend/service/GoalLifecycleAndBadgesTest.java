package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.GoalRequest;
import com.carbontrack.backend.dto.GoalResponse;
import com.carbontrack.backend.entity.Alert;
import com.carbontrack.backend.entity.Badge;
import com.carbontrack.backend.entity.Goal;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.entity.UserBadge;
import com.carbontrack.backend.event.GoalAchievedEvent;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.AlertRepository;
import com.carbontrack.backend.repository.BadgeRepository;
import com.carbontrack.backend.repository.GoalRepository;
import com.carbontrack.backend.repository.UserBadgeRepository;
import com.carbontrack.backend.repository.UserRepository;
import com.carbontrack.backend.service.impl.BadgeEventListener;
import com.carbontrack.backend.service.impl.GoalServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GoalLifecycleAndBadgesTest {

    private User user(Long id) {
        User u = new User();
        u.setId(id);
        u.setUsername("goal_user");
        u.setEmail("goal@example.com");
        u.setRole("USER");
        return u;
    }

    @Test
    void preservesAchievedAndMissedStatusesAndRejectsInvalidDates() {
        GoalRepository goalRepo = mock(GoalRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);
        UserRepository userRepo = mock(UserRepository.class);

        when(security.getCurrentUser()).thenReturn(user(1L));

        Goal achieved = new Goal();
        achieved.setId(10L);
        achieved.setUserId(1L);
        achieved.setTitle("Past Cap");
        achieved.setCategory("all");
        achieved.setPeriod("weekly");
        achieved.setTargetKg(20.0);
        achieved.setStartDate(LocalDate.now().minusDays(10));
        achieved.setEndDate(LocalDate.now().minusDays(3));
        achieved.setStatus("ACHIEVED");

        when(goalRepo.findByUserId(1L)).thenReturn(List.of(achieved));
        when(actRepo.sumEmissionsByUserAndDateRange(eq(1L), any(), any())).thenReturn(25.0);

        GoalServiceImpl service = new GoalServiceImpl(goalRepo, actRepo, security, userRepo);
        List<GoalResponse> list = service.getGoalsForCurrentUser();
        assertEquals("ACHIEVED", list.get(0).getStatus());

        // Reject endDate < startDate
        GoalRequest badDates = new GoalRequest();
        badDates.setTitle("Invalid");
        badDates.setCategory("all");
        badDates.setPeriod("weekly");
        badDates.setTargetKg(10.0);
        badDates.setStartDate(LocalDate.now());
        badDates.setEndDate(LocalDate.now().minusDays(1));
        assertThrows(ResponseStatusException.class, () -> service.createGoal(badDates));
    }

    @Test
    void goalEvaluationDoesNotFinalizeBeforeEndDateAndDeduplicatesAlerts() {
        GoalRepository goalRepo = mock(GoalRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
        AlertRepository alertRepo = mock(AlertRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        EmailService emailService = mock(EmailService.class);

        Goal endingToday = new Goal();
        endingToday.setId(1L);
        endingToday.setUserId(5L);
        endingToday.setTitle("Daily Cap");
        endingToday.setCategory("all");
        endingToday.setPeriod("daily");
        endingToday.setTargetKg(10.0);
        endingToday.setStartDate(LocalDate.now());
        endingToday.setEndDate(LocalDate.now());
        endingToday.setStatus("ACTIVE");

        when(goalRepo.findAll()).thenReturn(List.of(endingToday));
        when(userRepo.findById(5L)).thenReturn(Optional.of(user(5L)));
        when(actRepo.sumEmissionsByUserAndDateRange(eq(5L), any(), any())).thenReturn(12.0);

        Alert existingBreach = new Alert();
        existingBreach.setAlertType("THRESHOLD_BREACH");
        existingBreach.setMessage("Previous alert for 'Daily Cap' at 11.00 kg");
        when(alertRepo.findByUserIdAndAlertTypeAndCreatedAtAfter(eq(5L), eq("THRESHOLD_BREACH"), any()))
                .thenReturn(List.of(existingBreach));

        GoalEvaluationService eval = new GoalEvaluationService(goalRepo, actRepo, publisher, alertRepo, userRepo, emailService);
        eval.evaluateCompletedGoals();

        // Must stay ACTIVE on endDate (finalizes only when endDate < today)
        assertEquals("ACTIVE", endingToday.getStatus());
        verify(publisher, never()).publishEvent(any(GoalAchievedEvent.class));
        // Existing alert for 'Daily Cap' within 24h prevents duplicate spam even with new kg value
        verify(alertRepo, never()).save(any(Alert.class));
        verify(emailService, never()).sendNotificationAlertEmail(any(), any(), any(), any());
    }

    @Test
    void badgeListenerNeverFabricatesReductionSavingsWithoutPriorBaseline() {
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        BadgeRepository badgeRepo = mock(BadgeRepository.class);
        UserBadgeRepository userBadgeRepo = mock(UserBadgeRepository.class);
        GoalRepository goalRepo = mock(GoalRepository.class);
        AlertRepository alertRepo = mock(AlertRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        EmailService emailService = mock(EmailService.class);

        Goal achieved = new Goal();
        achieved.setId(7L);
        achieved.setUserId(3L);
        achieved.setCategory("electricity");
        achieved.setStartDate(LocalDate.of(2026, 12, 1));
        achieved.setEndDate(LocalDate.of(2026, 12, 7));
        achieved.setTargetKg(100.0);
        achieved.setCurrentKg(0.0);
        achieved.setTargetReductionPct(20.0);
        achieved.setStatus("ACHIEVED");

        Badge crusher = new Badge(1L, "Goal Crusher", "desc", "GOAL", 0.0);
        UserBadge existingCrusher = new UserBadge();
        existingCrusher.setUserId(3L);
        existingCrusher.setBadgeId(1L);
        when(badgeRepo.findAll()).thenReturn(List.of(crusher));
        when(userBadgeRepo.findByUserId(3L)).thenReturn(List.of(existingCrusher));
        when(goalRepo.findByUserIdAndStatus(3L, "ACHIEVED")).thenReturn(List.of(achieved));
        // No baseline activity in previous period
        when(actRepo.sumEmissionsByUserCategoryAndDateRange(eq(3L), anyString(), any(), any())).thenReturn(0.0);

        BadgeEventListener listener = new BadgeEventListener(
                actRepo, badgeRepo, userBadgeRepo, goalRepo, alertRepo, userRepo, emailService);
        listener.handleGoalAchieved(new GoalAchievedEvent(this, 3L, 7L));

        // Verify baseline lookup actually ran for both electricity and energy,
        // and NO fabricated reduction badges were created or awarded.
        verify(actRepo).sumEmissionsByUserCategoryAndDateRange(eq(3L), eq("electricity"), any(), any());
        verify(actRepo).sumEmissionsByUserCategoryAndDateRange(eq(3L), eq("energy"), any(), any());
        verify(badgeRepo, never()).save(any(Badge.class));
        verify(userBadgeRepo, never()).save(any(UserBadge.class));
    }
}
