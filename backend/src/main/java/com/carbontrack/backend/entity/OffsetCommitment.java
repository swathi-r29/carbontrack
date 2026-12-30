package com.carbontrack.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "offset_commitments")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OffsetCommitment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "organisation_id")
    private Long organisationId;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "project_id", nullable = false)
    private OffsetProject project;

    @Column(nullable = false)
    private Integer units;

    @Column(name = "estimated_offset_kg", nullable = false)
    private Double estimatedOffsetKg;

    @Column(name = "points_cost", nullable = false)
    private Integer pointsCost;

    @Column(name = "reference_id", nullable = false, unique = true, length = 40)
    private String referenceId;

    @Column(name = "idempotency_key", nullable = false, unique = true, length = 80)
    private String idempotencyKey;

    /** SIMULATED_PLEDGE — never claims real-world purchase or retirement. */
    @Column(nullable = false, length = 30)
    private String status = "SIMULATED_PLEDGE";

    @Column(name = "pledge_date", nullable = false)
    private LocalDate pledgeDate;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();
}
