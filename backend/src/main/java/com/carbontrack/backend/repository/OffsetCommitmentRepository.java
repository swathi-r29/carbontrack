package com.carbontrack.backend.repository;

import com.carbontrack.backend.entity.OffsetCommitment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OffsetCommitmentRepository extends JpaRepository<OffsetCommitment, Long> {
    List<OffsetCommitment> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);
    List<OffsetCommitment> findByOrganisationIdOrderByCreatedAtDescIdDesc(Long organisationId);
    Optional<OffsetCommitment> findByIdempotencyKey(String idempotencyKey);
}
