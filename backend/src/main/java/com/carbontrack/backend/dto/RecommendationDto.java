package com.carbontrack.backend.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class RecommendationDto {
    private String activityType;
    private String tip;
    private Double emissions;
    /** Origin of tip text: "GEMINI", "FALLBACK", or "EMPTY_HISTORY". */
    private String source;
    /** Normalized language code used to generate the tip (e.g. en, ta, hi). */
    private String language;

    public RecommendationDto(String activityType, String tip, Double emissions) {
        this(activityType, tip, emissions, null, null);
    }
}
