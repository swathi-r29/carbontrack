package com.carbontrack.backend.repository;

import com.carbontrack.backend.entity.OffsetBonusClaim;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface OffsetBonusClaimRepository extends JpaRepository<OffsetBonusClaim, Long> {
    List<OffsetBonusClaim> findByUserId(Long userId);
    boolean existsByUserIdAndClaimDate(Long userId, LocalDate claimDate);
}
