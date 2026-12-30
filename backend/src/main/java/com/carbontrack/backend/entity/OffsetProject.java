package com.carbontrack.backend.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "offset_projects")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OffsetProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Column(nullable = false, length = 160)
    private String title;

    @Column(nullable = false, length = 160)
    private String location;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(name = "unit_name", nullable = false, length = 40)
    private String unitName;

    @Column(name = "estimated_kg_co2e_per_unit", nullable = false)
    private Double estimatedKgCo2ePerUnit;

    @Column(name = "points_per_unit", nullable = false)
    private Integer pointsPerUnit;

    @Column(name = "reference_price_inr_per_unit", nullable = false)
    private Double referencePriceInrPerUnit = 0.0;

    /** ESTIMATED_DEMO — simulation catalog entry, not a verified registry credit. */
    @Column(name = "verification_status", nullable = false, length = 30)
    private String verificationStatus = "ESTIMATED_DEMO";

    @Column(length = 500)
    private String description;

    @Column(name = "icon_key", length = 40)
    private String iconKey;

    @Column(nullable = false)
    private Boolean active = true;
}
