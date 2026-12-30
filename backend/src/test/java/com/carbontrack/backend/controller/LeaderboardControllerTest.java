package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.LeaderboardResponse;
import com.carbontrack.backend.dto.LeaderboardUserResponse;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.Badge;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.BadgeRepository;
import com.carbontrack.backend.repository.ChallengeRepository;
import com.carbontrack.backend.repository.GoalRepository;
import com.carbontrack.backend.repository.UserBadgeRepository;
import com.carbontrack.backend.repository.UserRepository;
import com.carbontrack.backend.service.SecurityService;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LeaderboardControllerTest {

    @Test
    void separatesEmittedFromSavedProtectsAnonymousPrivacyAndPerformsNoDbWritesOnGet() {
        UserRepository userRepo = mock(UserRepository.class);
        ActivityLogRepository logRepo = mock(ActivityLogRepository.class);
        UserBadgeRepository userBadgeRepo = mock(UserBadgeRepository.class);
        BadgeRepository badgeRepo = mock(BadgeRepository.class);
        GoalRepository goalRepo = mock(GoalRepository.class);
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        SecurityService securityService = mock(SecurityService.class);

        Organisation org1 = new Organisation();
        org1.setId(1L);
        Organisation org2 = new Organisation();
        org2.setId(2L);

        User viewer = new User();
        viewer.setId(10L);
        viewer.setUsername("alice");
        viewer.setEmail("alice@example.com");
        viewer.setRole("USER");
        viewer.setStatus("ACTIVE");
        viewer.setOrganisation(org1);
        viewer.setIsAnonymous(false);

        User anon = new User();
        anon.setId(20L);
        anon.setUsername("secret_bob");
        anon.setEmail("bob@example.com");
        anon.setRole("USER");
        anon.setStatus("ACTIVE");
        anon.setOrganisation(org2);
        anon.setIsAnonymous(true);
        anon.setAnonymousName("Green Fox");

        User inactive = new User();
        inactive.setId(30L);
        inactive.setUsername("charlie");
        inactive.setEmail("charlie@example.com");
        inactive.setRole("USER");
        inactive.setStatus("ACTIVE");

        ActivityLog l1 = new ActivityLog();
        l1.setId(1L);
        l1.setUserId(10L);
        l1.setCategory("transport");
        l1.setActivityType("bus");
        l1.setCalculatedEmissions(12.5);
        l1.setLogDate(LocalDate.now());

        ActivityLog l2 = new ActivityLog();
        l2.setId(2L);
        l2.setUserId(20L);
        l2.setCategory("food");
        l2.setActivityType("vegetables");
        l2.setCalculatedEmissions(4.0);
        l2.setLogDate(LocalDate.now());

        when(securityService.getCurrentUser()).thenReturn(viewer);
        when(userRepo.findAll()).thenReturn(List.of(viewer, anon, inactive));
        when(logRepo.findAll()).thenReturn(List.of(l1, l2));
        when(userBadgeRepo.findAll()).thenReturn(List.of());
        when(badgeRepo.findAll()).thenReturn(List.of());
        when(challengeRepo.count()).thenReturn(3L);

        LeaderboardController controller = new LeaderboardController(
                userRepo, logRepo, userBadgeRepo, badgeRepo, goalRepo, challengeRepo, securityService);

        ResponseEntity<LeaderboardResponse> resp = controller.getLeaderboard();
        assertEquals(200, resp.getStatusCode().value());
        LeaderboardResponse body = resp.getBody();
        assertNotNull(body);

        // Semantics: emitted CO2 MUST NEVER be placed in totalCO2Saved
        assertEquals(16.5, body.getTotalCO2Emitted(), 0.001);
        assertEquals(0.0, body.getTotalCO2Saved(), 0.001);
        assertTrue(body.getDailyTrends().stream().allMatch(t -> t.getCo2Saved() == 0.0));

        // Ranking: active lowest emitter first, then higher emitter, then inactive
        assertEquals(3, body.getAll().size());
        LeaderboardUserResponse first = body.getAll().get(0);
        LeaderboardUserResponse second = body.getAll().get(1);
        LeaderboardUserResponse third = body.getAll().get(2);

        assertEquals(1, first.getRank());
        assertEquals("Green Fox", first.getUsername());
        assertEquals(4.0, first.getTotalCO2Emitted(), 0.001);
        assertEquals(0.0, first.getTotalCO2Saved(), 0.001);
        assertEquals(0.0, first.getTotalEmissionsSaved(), 0.001);
        assertNull(first.getOrganisationId(), "Anonymous user's cross-org ID must be hidden");

        assertEquals(2, second.getRank());
        assertEquals("alice", second.getUsername());
        assertEquals(12.5, second.getTotalCO2Emitted(), 0.001);
        assertTrue(Boolean.TRUE.equals(second.getCurrentUser()));
        assertNull(second.getAnonymousName());

        assertEquals(3, third.getRank());
        assertEquals("charlie", third.getUsername());
        assertEquals(0, third.getActivityCount());

        // Privacy: real username of anonymous user must never appear in recentAchievements
        assertFalse(body.getRecentAchievements().stream()
                .anyMatch(a -> "secret_bob".equals(a.getUser())));
        assertTrue(body.getRecentAchievements().stream()
                .anyMatch(a -> "Green Fox".equals(a.getUser())));

        // Strictly read-only GET: zero writes to badge/userBadge repositories
        verify(badgeRepo, never()).save(any(Badge.class));
        verify(userBadgeRepo, never()).saveAll(any());
        verify(userBadgeRepo, never()).deleteAll(any());
        verify(goalRepo, never()).findByUserIdAndStatus(any(), any());
    }

    @Test
    void searchClampsLimitAndStillFindsCurrentUser() {
        UserRepository userRepo = mock(UserRepository.class);
        ActivityLogRepository logRepo = mock(ActivityLogRepository.class);
        UserBadgeRepository userBadgeRepo = mock(UserBadgeRepository.class);
        BadgeRepository badgeRepo = mock(BadgeRepository.class);
        GoalRepository goalRepo = mock(GoalRepository.class);
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        SecurityService securityService = mock(SecurityService.class);

        User viewer = new User();
        viewer.setId(10L);
        viewer.setUsername("alice");
        viewer.setEmail("alice@example.com");
        viewer.setRole("USER");
        viewer.setStatus("ACTIVE");

        when(securityService.getCurrentUser()).thenReturn(viewer);
        when(userRepo.findAll()).thenReturn(List.of(viewer));
        when(logRepo.findAll()).thenReturn(List.of());
        when(userBadgeRepo.findAll()).thenReturn(List.of());
        when(badgeRepo.findAll()).thenReturn(List.of());

        LeaderboardController controller = new LeaderboardController(
                userRepo, logRepo, userBadgeRepo, badgeRepo, goalRepo, challengeRepo, securityService);

        LeaderboardResponse body = controller.searchLeaderboard("nonexistent", 99999).getBody();
        assertNotNull(body);
        assertEquals(0, body.getAll().size());
        assertNotNull(body.getCurrentUser());
        assertEquals("alice", body.getCurrentUser().getUsername());
    }
}
