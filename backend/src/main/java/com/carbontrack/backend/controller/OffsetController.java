package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.OffsetCommitmentRequest;
import com.carbontrack.backend.entity.OffsetProject;
import com.carbontrack.backend.service.OffsetService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/offsets")
public class OffsetController {

    private final OffsetService offsetService;

    public OffsetController(OffsetService offsetService) {
        this.offsetService = offsetService;
    }

    @GetMapping("/projects")
    public ResponseEntity<List<OffsetProject>> getProjects() {
        return ResponseEntity.ok(offsetService.getActiveProjects());
    }

    @GetMapping("/summary")
    public ResponseEntity<Map<String, Object>> getSummary() {
        return ResponseEntity.ok(offsetService.getCurrentUserSummary());
    }

    @PostMapping("/commitments")
    public ResponseEntity<Map<String, Object>> createCommitment(
            @Valid @RequestBody OffsetCommitmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(offsetService.createCommitment(request));
    }

    @DeleteMapping("/commitments/{id}")
    public ResponseEntity<Void> deleteCommitment(@PathVariable Long id) {
        offsetService.deleteCommitment(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/daily-bonus")
    public ResponseEntity<Map<String, Object>> claimDailyBonus() {
        return ResponseEntity.ok(offsetService.claimDailyBonus());
    }

    @GetMapping("/organisation-summary")
    @PreAuthorize("hasRole('ORG_ADMIN')")
    public ResponseEntity<Map<String, Object>> getOrganisationSummary() {
        return ResponseEntity.ok(offsetService.getOrganisationSummary());
    }
}
