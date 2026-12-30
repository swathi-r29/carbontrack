package com.carbontrack.backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class DailyTrendDto {
    private String day;
    private double co2Emitted;
    private long activities;

    public DailyTrendDto(String day, double co2Emitted, long activities) {
        this.day = day;
        this.co2Emitted = co2Emitted;
        this.activities = activities;
    }

    @JsonProperty("co2")
    public double getCo2() {
        return co2Emitted;
    }

    /**
     * Kept for JSON shape compatibility; never mirrors emitted CO2 as savings.
     */
    @JsonProperty("co2Saved")
    public double getCo2Saved() {
        return 0.0;
    }

    @JsonProperty("activityCount")
    public long getActivityCount() {
        return activities;
    }
}
