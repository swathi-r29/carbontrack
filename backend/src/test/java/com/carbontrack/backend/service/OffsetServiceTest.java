package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.OffsetCommitmentRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.Challenge;
import com.carbontrack.backend.entity.OffsetBonusClaim;
import com.carbontrack.backend.entity.OffsetCommitment;
import com.carbontrack.backend.entity.OffsetProject;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.entity.UserChallenge;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.OffsetBonusClaimRepository;
import com.carbontrack.backend.repository.OffsetCommitmentRepository;
import com.carbontrack.backend.repository.OffsetProjectRepository;
import com.carbontrack.backend.repository.UserChallengeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.datasource.SimpleDriverDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OffsetServiceTest {

    private User makeUser(Long id, String role, Long orgId) {
        User u = new User();
        u.setId(id);
        u.setUsername("user_" + id);
        u.setRole(role);
        if (orgId != null) {
            Organisation org = new Organisation();
            org.setId(orgId);
            u.setOrganisation(org);
        }
        return u;
    }

    private OffsetProject sampleProject() {
        return new OffsetProject(1L, "proj_reforest", "Western Ghats (Demo)",
                "India", "Reforestation", "Trees", 50.0, 250, 0.0,
                "ESTIMATED_DEMO", "Demo", "trees", true);
    }

    private ActivityLog sampleLog(Long userId, double emissions) {
        ActivityLog l = new ActivityLog();
        l.setUserId(userId);
        l.setCalculatedEmissions(emissions);
        return l;
    }

    @Test
    @SuppressWarnings("unchecked")
    void summaryUsesRealEmissionsZeroVerifiedAndAuditablePointsBalance() {
        OffsetProjectRepository projectRepo = mock(OffsetProjectRepository.class);
        OffsetCommitmentRepository commitRepo = mock(OffsetCommitmentRepository.class);
        OffsetBonusClaimRepository bonusRepo = mock(OffsetBonusClaimRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        SecurityService security = mock(SecurityService.class);

        when(security.getCurrentUser()).thenReturn(makeUser(1L, "USER", 10L));
        when(actRepo.findByUserIdOrderByIdDesc(1L)).thenReturn(List.of(sampleLog(1L, 12.5), sampleLog(1L, 7.5)));
        Challenge ch = new Challenge();
        ch.setXpReward(150);
        UserChallenge uc = new UserChallenge();
        uc.setStatus("COMPLETED");
        uc.setChallenge(ch);
        when(ucRepo.findByUserId(1L)).thenReturn(List.of(uc));
        when(bonusRepo.findByUserId(1L)).thenReturn(List.of(new OffsetBonusClaim(1L, 1L, LocalDate.now(), 150)));
        OffsetCommitment prior = new OffsetCommitment();
        prior.setId(5L);
        prior.setUserId(1L);
        prior.setProject(sampleProject());
        prior.setUnits(1);
        prior.setEstimatedOffsetKg(50.0);
        prior.setPointsCost(250);
        prior.setStatus("SIMULATED_PLEDGE");
        when(commitRepo.findByUserIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of(prior));

        OffsetService service = new OffsetService(projectRepo, commitRepo, bonusRepo, actRepo, ucRepo, security);
        Map<String, Object> summary = service.getCurrentUserSummary();

        assertEquals(20.0, (Double) summary.get("grossLoggedEmissionsKg"), 0.001);
        assertEquals(50.0, (Double) summary.get("estimatedCommittedOffsetKg"), 0.001);
        assertEquals(0.0, (Double) summary.get("netEstimatedEmissionsKg"), 0.001);
        assertEquals(0.0, (Double) summary.get("verifiedOffsetKg"), 0.001);

        Map<String, Object> points = (Map<String, Object>) summary.get("points");
        // 2 logs * 100 + 150 challenge + 150 bonus - 250 spent = 250
        assertEquals(250, points.get("availablePoints"));
        assertEquals(true, points.get("bonusClaimedToday"));
    }

    @Test
    void createCommitmentComputesServerSideEnforcesPointsAndHandlesIdempotency() {
        OffsetProjectRepository projectRepo = mock(OffsetProjectRepository.class);
        OffsetCommitmentRepository commitRepo = mock(OffsetCommitmentRepository.class);
        OffsetBonusClaimRepository bonusRepo = mock(OffsetBonusClaimRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        SecurityService security = mock(SecurityService.class);

        when(security.getCurrentUser()).thenReturn(makeUser(1L, "USER", 10L));
        when(projectRepo.findByCode("proj_reforest")).thenReturn(Optional.of(sampleProject()));
        when(actRepo.findByUserIdOrderByIdDesc(1L)).thenReturn(List.of(
                sampleLog(1L, 10.0), sampleLog(1L, 10.0), sampleLog(1L, 10.0)
        )); // 300 pts
        when(ucRepo.findByUserId(1L)).thenReturn(List.of());
        when(bonusRepo.findByUserId(1L)).thenReturn(List.of());
        when(commitRepo.findByUserIdOrderByCreatedAtDescIdDesc(1L)).thenReturn(List.of());
        when(commitRepo.findByIdempotencyKey("key-1")).thenReturn(Optional.empty());
        when(commitRepo.save(any(OffsetCommitment.class))).thenAnswer(inv -> {
            OffsetCommitment c = inv.getArgument(0);
            c.setId(99L);
            return c;
        });

        OffsetService service = new OffsetService(projectRepo, commitRepo, bonusRepo, actRepo, ucRepo, security);

        // Insufficient points (2 * 250 = 500 > 300)
        OffsetCommitmentRequest tooMuch = new OffsetCommitmentRequest();
        tooMuch.setProjectCode("proj_reforest");
        tooMuch.setUnits(2);
        tooMuch.setIdempotencyKey("key-1");
        ResponseStatusException lowPts = assertThrows(ResponseStatusException.class, () -> service.createCommitment(tooMuch));
        assertEquals(HttpStatus.BAD_REQUEST, lowPts.getStatusCode());

        // Valid pledge (1 * 250 = 250 <= 300)
        OffsetCommitmentRequest valid = new OffsetCommitmentRequest();
        valid.setProjectCode("proj_reforest");
        valid.setUnits(1);
        valid.setIdempotencyKey("key-1");
        Map<String, Object> created = service.createCommitment(valid);
        assertEquals(50.0, (Double) created.get("estimatedOffsetKg"), 0.001);
        assertEquals(250, created.get("pointsCost"));
        assertEquals("SIMULATED_PLEDGE", created.get("status"));
        assertTrue(String.valueOf(created.get("referenceId")).startsWith("CT-SIM-"));

        // Idempotent replay by same owner returns same commitment without saving again
        OffsetCommitment saved = new OffsetCommitment();
        saved.setId(99L);
        saved.setUserId(1L);
        saved.setProject(sampleProject());
        saved.setUnits(1);
        saved.setEstimatedOffsetKg(50.0);
        saved.setPointsCost(250);
        saved.setReferenceId("CT-SIM-2026-ABCDEF12");
        saved.setStatus("SIMULATED_PLEDGE");
        when(commitRepo.findByIdempotencyKey("key-1")).thenReturn(Optional.of(saved));

        Map<String, Object> replay = service.createCommitment(valid);
        assertEquals(99L, replay.get("id"));
        verify(commitRepo, times(1)).save(any());

        // Cross-user replay returns 409 Conflict
        when(security.getCurrentUser()).thenReturn(makeUser(2L, "USER", 20L));
        ResponseStatusException conflict = assertThrows(ResponseStatusException.class, () -> service.createCommitment(valid));
        assertEquals(HttpStatus.CONFLICT, conflict.getStatusCode());
    }

    @Test
    void enforcesOwnershipDuplicateBonusAndOrganisationIsolation() {
        OffsetProjectRepository projectRepo = mock(OffsetProjectRepository.class);
        OffsetCommitmentRepository commitRepo = mock(OffsetCommitmentRepository.class);
        OffsetBonusClaimRepository bonusRepo = mock(OffsetBonusClaimRepository.class);
        ActivityLogRepository actRepo = mock(ActivityLogRepository.class);
        UserChallengeRepository ucRepo = mock(UserChallengeRepository.class);
        SecurityService security = mock(SecurityService.class);

        OffsetCommitment ownedBy1 = new OffsetCommitment();
        ownedBy1.setId(7L);
        ownedBy1.setUserId(1L);
        ownedBy1.setOrganisationId(10L);
        ownedBy1.setEstimatedOffsetKg(50.0);
        ownedBy1.setPointsCost(250);
        ownedBy1.setProject(sampleProject());

        when(commitRepo.findById(7L)).thenReturn(Optional.of(ownedBy1));
        when(security.getCurrentUser()).thenReturn(makeUser(2L, "USER", 20L));

        OffsetService service = new OffsetService(projectRepo, commitRepo, bonusRepo, actRepo, ucRepo, security);
        assertThrows(AccessDeniedException.class, () -> service.deleteCommitment(7L));
        verify(commitRepo, never()).delete(any());

        // Duplicate daily bonus claim -> 409
        when(bonusRepo.existsByUserIdAndClaimDate(eq(2L), any(LocalDate.class))).thenReturn(true);
        ResponseStatusException bonusConflict = assertThrows(ResponseStatusException.class, service::claimDailyBonus);
        assertEquals(HttpStatus.CONFLICT, bonusConflict.getStatusCode());

        // Non-ORG_ADMIN blocked from organisation summary
        ResponseStatusException forbidden = assertThrows(ResponseStatusException.class, service::getOrganisationSummary);
        assertEquals(HttpStatus.FORBIDDEN, forbidden.getStatusCode());

        // ORG_ADMIN sees only own organisation's pledges
        when(security.getCurrentUser()).thenReturn(makeUser(5L, "ORG_ADMIN", 10L));
        when(commitRepo.findByOrganisationIdOrderByCreatedAtDescIdDesc(10L)).thenReturn(List.of(ownedBy1));
        Map<String, Object> orgSummary = service.getOrganisationSummary();
        assertEquals(10L, orgSummary.get("organisationId"));
        assertEquals(1, orgSummary.get("pledgeCount"));
        assertEquals(0.0, (Double) orgSummary.get("verifiedOffsetKg"), 0.001);
    }

    @Test
    void v25SchemaExecutesCleanlyInH2MySqlMode() throws Exception {
        String url = "jdbc:h2:mem:v25_offset_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1";
        SimpleDriverDataSource ds = new SimpleDriverDataSource(new org.h2.Driver(), url, "sa", "");
        try (Connection conn = DriverManager.getConnection(url, "sa", "")) {
            conn.createStatement().execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id BIGINT AUTO_INCREMENT PRIMARY KEY,
                    username VARCHAR(50) NOT NULL
                )
            """);
            ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                    new ClassPathResource("db/migration/V25__create_offset_hub_tables.sql")
            );
            populator.setSqlScriptEncoding("UTF-8");
            populator.execute(ds);

            try (ResultSet rs = conn.createStatement().executeQuery(
                    "SELECT COUNT(*) FROM information_schema.tables WHERE table_name IN ('offset_projects','offset_commitments','offset_bonus_claims')")) {
                assertTrue(rs.next());
                assertEquals(3, rs.getInt(1));
            }
        }
    }
}
