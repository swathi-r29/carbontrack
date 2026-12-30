package com.carbontrack.backend.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FileUploadServiceTest {

    private final FileUploadService service = new FileUploadService();

    @Test
    void rejectsSvgAndSpoofedPng() {
        MockMultipartFile svg = new MockMultipartFile("file", "x.svg", "image/svg+xml", "<svg></svg>".getBytes());
        assertThrows(IllegalArgumentException.class, () -> service.storeAsDataUri(svg));

        MockMultipartFile fakePng = new MockMultipartFile("file", "x.png", "image/png", "not-actually-a-png-file".getBytes());
        assertThrows(IllegalArgumentException.class, () -> service.storeAsDataUri(fakePng));

        assertFalse(FileUploadService.isSafeImageDataUri("data:image/svg+xml;base64,PHN2Zz4="));
        assertFalse(FileUploadService.isSafeImageDataUri("javascript:alert(1)"));
    }

    @Test
    void acceptsValidPngMagicBytes() {
        byte[] validPng = new byte[]{
                (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0, 1, 2
        };
        MockMultipartFile png = new MockMultipartFile("file", "avatar.png", "image/png", validPng);
        String uri = service.storeAsDataUri(png);
        assertTrue(uri.startsWith("data:image/png;base64,"));
        assertTrue(FileUploadService.isSafeImageDataUri(uri));
    }
}
