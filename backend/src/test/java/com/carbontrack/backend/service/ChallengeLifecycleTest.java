package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.ChallengeResponse;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.Challenge;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.entity.UserChallenge;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.AlertRepository;
import com.carbontrack.backend.repository.ChallengeRepository;
import com.carbontrack.backend.repository.UserChallengeRepository;
import com.carbontrack.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ChallengeLifecycleTest {

    private User user(Long id, Long orgId) {
        User u = new User();
        u.setId(id);
        u.setUsername("u" + id);
        if (orgId != null) {
            Organisation o = new Organisation();
            o.setId(orgId);
            u.setOrganisation(o);
        }
        return u;
    }

    private ActivityLog logEntry(Long userId, String cat, double kg, LocalDate date) {
        ActivityLog l = new ActivityLog();
        l.setUserId(userId);
        l.setCategory(cat);
        l.setCalculatedEmissions(kg);
        l.setLogDate(date);
        return l;
    }

    @Test
    void getChallengesIsStrictlyReadOnlyAndRespectsOrgIsolation() {
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);

        when(security.getCurrentUser()).thenReturn(user(1L, 10L));

        Challenge global = new Challenge(1L, "First Step", "", "all", "LOG_ENTRIES", 1.0, 50, "star", "one_time", null);
        Challenge org2 = new Challenge(2L, "Secret Org2", "", "all", "LOG_ENTRIES", 1.0, 50, "star", "weekly", 20L);
        UserChallenge uc = new UserChallenge(5L, 1L, global, "IN_PROGRESS", 0.0, LocalDate.now(), null);

        when(challengeRepo.findAll()).thenReturn(List.of(global, org2));
        when(ucRepo.findByUserId(1L)).thenReturn(List.of(uc));
        when(actRepo.findByUserIdOrderByIdDesc(1L)).thenReturn(List.of(logEntry(1L, "transport", 2.0, LocalDate.now())));

        ChallengeService service = new ChallengeService(
                challengeRepo, ucRepo, actRepo, security,
                mock(AlertRepository.class), mock(UserRepository.class), mock(EmailService.class));

        List<ChallengeResponse> result = service.getAllChallengesForUser();
        assertEquals(1, result.size());
        assertEquals("First Step", result.get(0).getTitle());
        assertEquals(1.0, result.get(0).getProgressValue(), 0.001);
        // GET must NEVER write to DB
        verify(ucRepo, never()).save(any());
    }

    @Test
    void completedChallengeIsNeverRevertedOnNewWeekAndShoppingDetoxRequiresActivity() {
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);

        Challenge weekly = new Challenge(1L, "Green Commuter", "", "transport", "STAY_UNDER", 5.0, 150, "car", "weekly", null);
        UserChallenge completed = new UserChallenge(9L, 1L, weekly, "COMPLETED", 2.0, LocalDate.now().minusDays(8), LocalDate.now().minusDays(1));

        when(ucRepo.findByUserId(1L)).thenReturn(List.of(completed));
        when(actRepo.findByUserIdOrderByIdDesc(1L)).thenReturn(List.of());

        ChallengeService service = new ChallengeService(
                challengeRepo, ucRepo, actRepo, security,
                mock(AlertRepository.class), mock(UserRepository.class), mock(EmailService.class));

        service.evaluateUserChallenges(1L);
        assertEquals("COMPLETED", completed.getStatus());
        verify(ucRepo, never()).save(completed);

        // Shopping Detox on a Sunday: inactive user must NOT complete; active user with 0 shopping MUST complete
        Challenge shoppingDetox = new Challenge(2L, "Shopping Detox", "", "shopping", "STAY_UNDER", 0.01, 180, "shopping-bag", "weekly", null);
        LocalDate sunday = LocalDate.now().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        assertFalse(service.isChallengeComplete(shoppingDetox, 0.0, List.of(), sunday));
        assertTrue(service.isChallengeComplete(
                shoppingDetox,
                0.0,
                List.of(logEntry(1L, "food", 3.0, sunday)),
                sunday
        ));
    }

    @Test
    void joinChallengeIsIdempotentAndRespectsWeeklyPeriodWindow() {
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        SecurityService security = mock(SecurityService.class);

        when(security.getCurrentUser()).thenReturn(user(1L, null));
        Challenge weeklyEntries = new Challenge(3L, "Plant Power Week", "", "food", "LOG_ENTRIES", 3.0, 100, "salad", "weekly", null);
        UserChallenge existing = new UserChallenge(11L, 1L, weeklyEntries, "IN_PROGRESS", 1.0, LocalDate.now(), null);

        when(challengeRepo.findById(3L)).thenReturn(Optional.of(weeklyEntries));
        when(ucRepo.findByUserIdAndChallenge_Id(1L, 3L)).thenReturn(Optional.of(existing));

        ChallengeService service = new ChallengeService(
                challengeRepo, ucRepo, actRepo, security,
                mock(AlertRepository.class), mock(UserRepository.class), mock(EmailService.class));

        ChallengeResponse res = service.joinChallenge(3L);
        assertEquals(1.0, res.getProgressValue(), 0.001);
        verify(ucRepo, never()).save(any());

        // Old food log from 14 days ago must NOT count toward this week's LOG_ENTRIES
        LocalDate monday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<ActivityLog> logs = List.of(
                logEntry(1L, "food", 2.0, monday.minusDays(10)),
                logEntry(1L, "food", 2.0, monday)
        );
        assertEquals(1.0, service.computeProgress(weeklyEntries, logs, monday), 0.001);
    }
}
