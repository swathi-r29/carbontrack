package com.carbontrack.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Entity
@Table(name = "offset_bonus_claims",
       uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "claim_date"}))
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OffsetBonusClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "claim_date", nullable = false)
    private LocalDate claimDate;

    @Column(name = "points_awarded", nullable = false)
    private Integer pointsAwarded;
}
