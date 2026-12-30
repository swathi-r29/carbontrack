package com.carbontrack.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.time.LocalDate;

public class TransportLogRequest {

    @NotBlank(message = "Transport mode is required")
    private String transportMode;

    @NotNull(message = "Distance is required")
    @PositiveOrZero(message = "Distance must be non-negative")
    private Double distance;

    private String unit; // optional — defaults to "km" in the controller

    @Min(value = 1, message = "Passengers must be at least 1")
    @Max(value = 20, message = "Passengers must be 20 or fewer")
    private Integer passengers; // optional — carpool sharing applies to private car/taxi modes only

    @NotNull(message = "Log date is required")
    private LocalDate logDate;

    private String notes;

    public TransportLogRequest() {}

    public String getTransportMode() { return transportMode; }
    public void setTransportMode(String transportMode) { this.transportMode = transportMode; }

    public Double getDistance() { return distance; }
    public void setDistance(Double distance) { this.distance = distance; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public Integer getPassengers() { return passengers; }
    public void setPassengers(Integer passengers) { this.passengers = passengers; }

    public LocalDate getLogDate() { return logDate; }
    public void setLogDate(LocalDate logDate) { this.logDate = logDate; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
}
