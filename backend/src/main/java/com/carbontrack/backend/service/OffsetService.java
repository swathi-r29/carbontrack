package com.carbontrack.backend.service;

import com.carbontrack.backend.dto.OffsetCommitmentRequest;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.entity.OffsetBonusClaim;
import com.carbontrack.backend.entity.OffsetCommitment;
import com.carbontrack.backend.entity.OffsetProject;
import com.carbontrack.backend.entity.User;
import com.carbontrack.backend.entity.UserChallenge;
import com.carbontrack.backend.exception.ResourceNotFoundException;
import com.carbontrack.backend.repository.ActivityLogRepository;
import com.carbontrack.backend.repository.OffsetBonusClaimRepository;
import com.carbontrack.backend.repository.OffsetCommitmentRepository;
import com.carbontrack.backend.repository.OffsetProjectRepository;
import com.carbontrack.backend.repository.UserChallengeRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class OffsetService {

    public static final int POINTS_PER_ACTIVITY = 100;
    public static final int DAILY_BONUS_POINTS = 150;
    public static final int MAX_UNITS_PER_PLEDGE = 100;

    private final OffsetProjectRepository projectRepository;
    private final OffsetCommitmentRepository commitmentRepository;
    private final OffsetBonusClaimRepository bonusClaimRepository;
    private final ActivityLogRepository activityLogRepository;
    private final UserChallengeRepository userChallengeRepository;
    private final SecurityService securityService;

    public OffsetService(OffsetProjectRepository projectRepository,
                         OffsetCommitmentRepository commitmentRepository,
                         OffsetBonusClaimRepository bonusClaimRepository,
                         ActivityLogRepository activityLogRepository,
                         UserChallengeRepository userChallengeRepository,
                         SecurityService securityService) {
        this.projectRepository = projectRepository;
        this.commitmentRepository = commitmentRepository;
        this.bonusClaimRepository = bonusClaimRepository;
        this.activityLogRepository = activityLogRepository;
        this.userChallengeRepository = userChallengeRepository;
        this.securityService = securityService;
    }

    @Transactional(readOnly = true)
    public List<OffsetProject> getActiveProjects() {
        return projectRepository.findByActiveTrueOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getCurrentUserSummary() {
        User user = securityService.getCurrentUser();
        Long userId = user.getId();
        LocalDate today = LocalDate.now();

        List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(userId);
        List<OffsetCommitment> commitments = commitmentRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        Map<String, Object> points = calculatePointsBreakdown(userId, logs, commitments, today);

        double grossKg = round(logs.stream()
                .mapToDouble(l -> l.getCalculatedEmissions() == null ? 0.0 : l.getCalculatedEmissions())
                .sum());
        double estimatedCommittedKg = round(commitments.stream()
                .mapToDouble(c -> c.getEstimatedOffsetKg() == null ? 0.0 : c.getEstimatedOffsetKg())
                .sum());
        double netEstimatedKg = round(Math.max(0.0, grossKg - estimatedCommittedKg));

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("grossLoggedEmissionsKg", grossKg);
        response.put("estimatedCommittedOffsetKg", estimatedCommittedKg);
        response.put("netEstimatedEmissionsKg", netEstimatedKg);
        // Honest accounting: CarbonTrack does not retire real-world verified credits.
        response.put("verifiedOffsetKg", 0.0);
        response.put("points", points);
        response.put("commitments", commitments.stream().map(this::toCommitmentMap).toList());
        response.put("disclaimer", "Offset pledges in CarbonTrack are estimated Eco-Points simulations only and do not represent real-world purchases, certified credits, or verified carbon reductions.");
        return response;
    }

    @Transactional
    public Map<String, Object> createCommitment(OffsetCommitmentRequest request) {
        User user = securityService.getCurrentUser();
        Long userId = user.getId();
        String idempotencyKey = request.getIdempotencyKey() == null ? "" : request.getIdempotencyKey().trim();
        if (idempotencyKey.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Idempotency key is required");
        }
        int units = request.getUnits() == null ? 0 : request.getUnits();
        if (units < 1 || units > MAX_UNITS_PER_PLEDGE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Units must be between 1 and " + MAX_UNITS_PER_PLEDGE);
        }

        // Idempotent replay handling (strictly scoped to owner)
        Optional<OffsetCommitment> existing = commitmentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            if (!userId.equals(existing.get().getUserId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate request key");
            }
            return toCommitmentMap(existing.get());
        }

        String projectCode = request.getProjectCode() == null ? "" : request.getProjectCode().trim().toLowerCase(Locale.ROOT);
        OffsetProject project = projectRepository.findByCode(projectCode)
                .filter(p -> Boolean.TRUE.equals(p.getActive()))
                .orElseThrow(() -> new ResourceNotFoundException("Offset project not found: " + projectCode));

        if (project.getEstimatedKgCo2ePerUnit() == null || project.getEstimatedKgCo2ePerUnit() <= 0
                || project.getPointsPerUnit() == null || project.getPointsPerUnit() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Project configuration is invalid");
        }

        int pointsCost = Math.multiplyExact(project.getPointsPerUnit(), units);
        double estimatedOffsetKg = round(project.getEstimatedKgCo2ePerUnit() * units);

        LocalDate today = LocalDate.now();
        List<ActivityLog> logs = activityLogRepository.findByUserIdOrderByIdDesc(userId);
        List<OffsetCommitment> existingCommitments = commitmentRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId);
        int availablePoints = (int) calculatePointsBreakdown(userId, logs, existingCommitments, today).get("availablePoints");

        if (availablePoints < pointsCost) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Insufficient Eco-Points: need " + pointsCost + " points, available " + availablePoints);
        }

        OffsetCommitment commitment = new OffsetCommitment();
        commitment.setUserId(userId);
        commitment.setOrganisationId(user.getOrganisation() != null ? user.getOrganisation().getId() : null);
        commitment.setProject(project);
        commitment.setUnits(units);
        commitment.setEstimatedOffsetKg(estimatedOffsetKg);
        commitment.setPointsCost(pointsCost);
        commitment.setReferenceId(generateReferenceId(today.getYear()));
        commitment.setIdempotencyKey(idempotencyKey);
        commitment.setStatus("SIMULATED_PLEDGE");
        commitment.setPledgeDate(today);
        commitment.setCreatedAt(Instant.now());

        try {
            commitment = commitmentRepository.save(commitment);
        } catch (DataIntegrityViolationException ex) {
            OffsetCommitment concurrent = commitmentRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> ex);
            if (!userId.equals(concurrent.getUserId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Duplicate request key");
            }
            return toCommitmentMap(concurrent);
        }
        return toCommitmentMap(commitment);
    }

    @Transactional
    public void deleteCommitment(Long id) {
        User user = securityService.getCurrentUser();
        OffsetCommitment commitment = commitmentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offset pledge not found: " + id));
        if (!user.getId().equals(commitment.getUserId())) {
            throw new AccessDeniedException("You do not have permission to remove this offset pledge");
        }
        commitmentRepository.delete(commitment);
    }

    @Transactional
    public Map<String, Object> claimDailyBonus() {
        User user = securityService.getCurrentUser();
        Long userId = user.getId();
        LocalDate today = LocalDate.now();

        if (bonusClaimRepository.existsByUserIdAndClaimDate(userId, today)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Daily bonus already claimed today");
        }

        OffsetBonusClaim claim = new OffsetBonusClaim();
        claim.setUserId(userId);
        claim.setClaimDate(today);
        claim.setPointsAwarded(DAILY_BONUS_POINTS);

        try {
            bonusClaimRepository.save(claim);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Daily bonus already claimed today");
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("pointsAwarded", DAILY_BONUS_POINTS);
        res.put("claimDate", today.toString());
        res.put("points", calculatePointsBreakdown(
                userId,
                activityLogRepository.findByUserIdOrderByIdDesc(userId),
                commitmentRepository.findByUserIdOrderByCreatedAtDescIdDesc(userId),
                today
        ));
        return res;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOrganisationSummary() {
        User admin = securityService.getCurrentUser();
        if (!"ORG_ADMIN".equalsIgnoreCase(admin.getRole()) || admin.getOrganisation() == null) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organisation administrator access required");
        }
        Long orgId = admin.getOrganisation().getId();
        List<OffsetCommitment> orgCommitments = commitmentRepository.findByOrganisationIdOrderByCreatedAtDescIdDesc(orgId);
        double totalEstimatedKg = round(orgCommitments.stream()
                .mapToDouble(c -> c.getEstimatedOffsetKg() == null ? 0.0 : c.getEstimatedOffsetKg())
                .sum());
        int totalPointsCommitted = orgCommitments.stream()
                .mapToInt(c -> c.getPointsCost() == null ? 0 : c.getPointsCost())
                .sum();

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("organisationId", orgId);
        res.put("pledgeCount", orgCommitments.size());
        res.put("estimatedCommittedOffsetKg", totalEstimatedKg);
        res.put("verifiedOffsetKg", 0.0);
        res.put("totalPointsCommitted", totalPointsCommitted);
        res.put("commitments", orgCommitments.stream().map(this::toCommitmentMap).toList());
        return res;
    }

    private Map<String, Object> calculatePointsBreakdown(
            Long userId,
            List<ActivityLog> logs,
            List<OffsetCommitment> commitments,
            LocalDate today) {
        int earnedFromActivities = (logs == null ? 0 : logs.size()) * POINTS_PER_ACTIVITY;
        int earnedFromChallenges = userChallengeRepository.findByUserId(userId).stream()
                .filter(uc -> "COMPLETED".equalsIgnoreCase(uc.getStatus()))
                .mapToInt(this::challengeXp)
                .sum();
        List<OffsetBonusClaim> claims = bonusClaimRepository.findByUserId(userId);
        int earnedFromBonuses = claims.stream()
                .mapToInt(c -> c.getPointsAwarded() == null ? 0 : c.getPointsAwarded())
                .sum();
        boolean bonusClaimedToday = claims.stream().anyMatch(c -> today.equals(c.getClaimDate()));
        int spentOnPledges = commitments.stream()
                .mapToInt(c -> c.getPointsCost() == null ? 0 : c.getPointsCost())
                .sum();
        int availablePoints = Math.max(0, earnedFromActivities + earnedFromChallenges + earnedFromBonuses - spentOnPledges);

        Map<String, Object> points = new LinkedHashMap<>();
        points.put("earnedFromActivities", earnedFromActivities);
        points.put("earnedFromChallenges", earnedFromChallenges);
        points.put("earnedFromBonuses", earnedFromBonuses);
        points.put("spentOnPledges", spentOnPledges);
        points.put("availablePoints", availablePoints);
        points.put("bonusClaimedToday", bonusClaimedToday);
        return points;
    }

    private int challengeXp(UserChallenge uc) {
        if (uc.getChallenge() == null || uc.getChallenge().getXpReward() == null) return 0;
        return uc.getChallenge().getXpReward();
    }

    private Map<String, Object> toCommitmentMap(OffsetCommitment c) {
        OffsetProject p = c.getProject();
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", c.getId());
        row.put("projectId", p != null ? p.getId() : null);
        row.put("projectCode", p != null ? p.getCode() : "");
        row.put("projectTitle", p != null ? p.getTitle() : "");
        row.put("location", p != null ? p.getLocation() : "");
        row.put("category", p != null ? p.getCategory() : "");
        row.put("unitName", p != null ? p.getUnitName() : "");
        row.put("verificationStatus", p != null ? p.getVerificationStatus() : "ESTIMATED_DEMO");
        row.put("units", c.getUnits());
        row.put("estimatedOffsetKg", c.getEstimatedOffsetKg());
        row.put("pointsCost", c.getPointsCost());
        row.put("referenceId", c.getReferenceId());
        row.put("status", c.getStatus());
        row.put("pledgeDate", c.getPledgeDate() != null ? c.getPledgeDate().toString() : "");
        row.put("createdAt", c.getCreatedAt() != null ? c.getCreatedAt().toString() : "");
        return row;
    }

    private String generateReferenceId(int year) {
        return "CT-SIM-" + year + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase(Locale.ROOT);
    }

    private double round(double v) {
        return Math.round(v * 100.0) / 100.0;
    }
}
