package com.carbontrack.backend.dto;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SustainabilityPreferences {
    private String preferredUnit;      // e.g. "km", "miles"
    private Boolean goalVisibility;    // e.g. true (public) or false (private)
    private Boolean emailNotifications = true;
    private Boolean emailAlerts = true;
    private Boolean emailSuggestions = true;
    private String language = "en";    // en, ta, hi, es, fr, de, ar, zh, ja
}
