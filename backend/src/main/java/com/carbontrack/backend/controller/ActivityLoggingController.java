package com.carbontrack.backend.controller;

import com.carbontrack.backend.dto.*;
import com.carbontrack.backend.entity.ActivityLog;
import com.carbontrack.backend.service.ActivityLoggingService;
import com.carbontrack.backend.service.GeminiClientService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@RestController
@RequestMapping("/api/activity-logs")
public class ActivityLoggingController {

    private static final Set<String> CARPOOL_SHAREABLE_MODES = Set.of(
            "car", "car_petrol", "car_diesel", "car_electric", "car_hybrid", "taxi"
    );

    private final ActivityLoggingService activityLoggingService;
    private final GeminiClientService geminiClientService;

    public ActivityLoggingController(ActivityLoggingService activityLoggingService,
            GeminiClientService geminiClientService) {
        this.activityLoggingService = activityLoggingService;
        this.geminiClientService = geminiClientService;
    }

    @GetMapping
    public ResponseEntity<List<ActivityLog>> getAllLogs() {
        return ResponseEntity.ok(activityLoggingService.getLogsForCurrentUser());
    }

    @PostMapping
    public ResponseEntity<ActivityLog> createGenericLog(@Valid @RequestBody ActivityLogRequest request) {
        return ResponseEntity.ok(activityLoggingService.logActivity(request));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ActivityLog> updateLog(@PathVariable Long id, @Valid @RequestBody ActivityLogRequest request) {
        return ResponseEntity.ok(activityLoggingService.updateActivity(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteLog(@PathVariable Long id) {
        activityLoggingService.deleteActivity(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/transport")
    public ResponseEntity<ActivityLog> createTransportLog(@Valid @RequestBody TransportLogRequest request) {
        String mode = request.getTransportMode().trim().toLowerCase(Locale.ROOT);
        String unit = (request.getUnit() != null && !request.getUnit().isBlank())
                ? request.getUnit().trim().toLowerCase(Locale.ROOT)
                : "km";
        double originalDistance = request.getDistance();
        int passengers = request.getPassengers() != null ? request.getPassengers() : 1;
        double effectiveDistance = originalDistance;
        String notes = request.getNotes();

        if (passengers > 1 && CARPOOL_SHAREABLE_MODES.contains(mode)) {
            effectiveDistance = originalDistance / passengers;
            String shareNote = String.format(Locale.ROOT,
                    "[Carpool: %.2f %s / %d passengers = %.2f passenger-%s]",
                    originalDistance, unit, passengers, effectiveDistance, unit);
            notes = (notes == null || notes.isBlank()) ? shareNote : notes.trim() + " " + shareNote;
        }

        ActivityLogRequest internalRequest = new ActivityLogRequest(
                "transport",
                mode,
                effectiveDistance,
                unit,
                request.getLogDate());
        internalRequest.setNotes(notes);
        return ResponseEntity.ok(activityLoggingService.logActivity(internalRequest));
    }

    @PostMapping("/electricity")
    public ResponseEntity<ActivityLog> createElectricityLog(@Valid @RequestBody ElectricityLogRequest request) {
        ActivityLogRequest internalRequest = new ActivityLogRequest(
                "electricity",
                request.getEnergySource().toLowerCase(),
                request.getKwhConsumed(),
                request.getUnit() != null ? request.getUnit() : "kWh",
                request.getLogDate());
        internalRequest.setNotes(request.getNotes());
        return ResponseEntity.ok(activityLoggingService.logActivity(internalRequest));
    }

    @PostMapping("/food")
    public ResponseEntity<ActivityLog> createFoodLog(@Valid @RequestBody FoodLogRequest request) {
        String unit = (request.getUnit() != null && !request.getUnit().isBlank())
                ? request.getUnit().toLowerCase()
                : "servings";
        ActivityLogRequest internalRequest = new ActivityLogRequest(
                "food",
                request.getMealType().toLowerCase(),
                request.getAmount(),
                unit,
                request.getLogDate());
        internalRequest.setNotes(request.getNotes());
        return ResponseEntity.ok(activityLoggingService.logActivity(internalRequest));
    }

    @PostMapping("/shopping")
    public ResponseEntity<ActivityLog> createShoppingLog(@Valid @RequestBody ShoppingLogRequest request) {
        String currency = (request.getCurrency() != null && !request.getCurrency().isBlank())
                ? request.getCurrency().toLowerCase()
                : "items";
        ActivityLogRequest internalRequest = new ActivityLogRequest(
                "shopping",
                request.getProductCategory().toLowerCase(),
                request.getSpendAmount(),
                currency,
                request.getLogDate());
        internalRequest.setNotes(request.getNotes());
        return ResponseEntity.ok(activityLoggingService.logActivity(internalRequest));
    }

    private static final long MAX_RECEIPT_BYTES = 5L * 1024L * 1024L; // 5 MB

    @PostMapping("/scan")
    public ResponseEntity<?> scanReceipt(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "Receipt image is required"));
        }
        if (file.getSize() > MAX_RECEIPT_BYTES) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "Receipt image must be 5 MB or smaller"));
        }
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase().trim() : "";
        if (!com.carbontrack.backend.service.FileUploadService.ALLOWED_IMAGE_TYPES.contains(contentType)) {
            return ResponseEntity.badRequest().body(java.util.Map.of("error", "Only PNG, JPEG, WebP, or GIF images are supported"));
        }
        try {
            byte[] bytes = file.getBytes();
            if (!com.carbontrack.backend.service.FileUploadService.hasValidImageMagicBytes(bytes, contentType)) {
                return ResponseEntity.badRequest().body(java.util.Map.of("error", "Uploaded file is not a valid image"));
            }
            String originalFilename = file.getOriginalFilename();
            ActivityScanResponse response = geminiClientService.parseReceiptImage(bytes, contentType, originalFilename);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(java.util.Map.of("error", "Failed to process receipt image"));
        }
    }
}