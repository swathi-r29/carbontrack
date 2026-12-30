package com.carbontrack.backend.service;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;

@Service
public class FileUploadService {

    public static final long MAX_AVATAR_BYTES = 2L * 1024L * 1024L; // 2 MB
    public static final Set<String> ALLOWED_IMAGE_TYPES = Set.of(
            "image/png",
            "image/jpeg",
            "image/jpg",
            "image/webp",
            "image/gif"
    );

    /**
     * Validate image MIME type, size, and magic bytes, then persist avatar directly
     * as a base64 data URI in the database (users.avatar_url LONGTEXT).
     * Rejects SVG (XSS risk) and spoofed non-image payloads.
     */
    public String storeAsDataUri(MultipartFile file) {
        try {
            if (file == null || file.isEmpty()) {
                throw new IllegalArgumentException("Avatar image cannot be empty");
            }
            if (file.getSize() > MAX_AVATAR_BYTES) {
                throw new IllegalArgumentException("Avatar image must be 2 MB or smaller");
            }
            String contentType = file.getContentType() != null
                    ? file.getContentType().toLowerCase(Locale.ROOT).trim()
                    : "";
            if (!ALLOWED_IMAGE_TYPES.contains(contentType)) {
                throw new IllegalArgumentException("Only PNG, JPEG, WebP, or GIF images are allowed");
            }
            byte[] bytes = file.getBytes();
            if (!hasValidImageMagicBytes(bytes, contentType)) {
                throw new IllegalArgumentException("Uploaded file content does not match a supported image format");
            }
            String normalizedType = "image/jpg".equals(contentType) ? "image/jpeg" : contentType;
            String base64 = Base64.getEncoder().encodeToString(bytes);
            return "data:" + normalizedType + ";base64," + base64;
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded avatar image", e);
        }
    }

    public static boolean hasValidImageMagicBytes(byte[] bytes, String contentType) {
        if (bytes == null || bytes.length < 12) return false;
        return switch (contentType) {
            case "image/png" ->
                    (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
            case "image/jpeg", "image/jpg" ->
                    (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
            case "image/gif" ->
                    bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == '8';
            case "image/webp" ->
                    bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                            && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P';
            default -> false;
        };
    }

    public static boolean isSafeImageDataUri(String value) {
        if (value == null || value.isBlank()) return true;
        String trimmed = value.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://")) {
            return true;
        }
        if (lower.startsWith("data:")) {
            if (lower.contains("svg")) return false;
            return (lower.startsWith("data:image/png;base64,")
                    || lower.startsWith("data:image/jpeg;base64,")
                    || lower.startsWith("data:image/webp;base64,")
                    || lower.startsWith("data:image/gif;base64,"))
                    && trimmed.length() <= 3_000_000;
        }
        return false;
    }
}
