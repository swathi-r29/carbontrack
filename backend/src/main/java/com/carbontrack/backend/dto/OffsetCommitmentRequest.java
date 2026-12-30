package com.carbontrack.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * Request body for creating a simulated Eco-Points offset pledge.
 * Prices, point costs, estimated kg CO2e, and statuses are computed strictly
 * on the server from the catalog row; client values are ignored.
 */
@Data
public class OffsetCommitmentRequest {

    @NotBlank(message = "Project code is required")
    @Size(max = 50, message = "Project code is too long")
    private String projectCode;

    @NotNull(message = "Units are required")
    @Min(value = 1, message = "Units must be at least 1")
    @Max(value = 100, message = "Units cannot exceed 100 per pledge")
    private Integer units;

    @NotBlank(message = "Idempotency key is required")
    @Size(max = 80, message = "Idempotency key is too long")
    private String idempotencyKey;
}
