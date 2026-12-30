package com.carbontrack.backend.repository;

import com.carbontrack.backend.entity.OffsetProject;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OffsetProjectRepository extends JpaRepository<OffsetProject, Long> {
    List<OffsetProject> findByActiveTrueOrderByIdAsc();
    Optional<OffsetProject> findByCode(String code);
}
