package com.carbontrack.backend.service;

import com.carbontrack.backend.entity.Challenge;
import com.carbontrack.backend.entity.Organisation;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.AlertRepository;
import com.carbontrack.backend.repository.ChallengeRepository;
import com.carbontrack.backend.repository.UserChallengeRepository;
import com.carbontrack.backend.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ChallengeTenantIsolationTest {

    @Test
    void userCannotJoinAnotherOrganisationsPrivateChallenge() {
        ChallengeRepository challengeRepo = mock(ChallengeRepository.class);
        UserChallengeRepository userChallengeRepo = mock(UserChallengeRepository.class);
        ActivityLogRepository activityRepo = mock(ActivityLogRepository.class);
        AlertRepository alertRepo = mock(AlertRepository.class);
        UserRepository userRepo = mock(UserRepository.class);
        SecurityService securityService = mock(SecurityService.class);
        EmailService emailService = mock(EmailService.class);

        Organisation org1 = new Organisation();
        org1.setId(1L);
        User user = new User();
        user.setId(10L);
        user.setOrganisation(org1);

        Challenge privateChallenge = new Challenge();
        privateChallenge.setId(99L);
        privateChallenge.setOrganisationId(2L);

        when(securityService.getCurrentUser()).thenReturn(user);
        when(challengeRepo.findById(99L)).thenReturn(Optional.of(privateChallenge));

        ChallengeService service = new ChallengeService(
                challengeRepo, userChallengeRepo, activityRepo, securityService, alertRepo, userRepo, emailService);

        assertThrows(AccessDeniedException.class, () -> service.joinChallenge(99L));
    }
}
