package com.careerradar.application.dto;

import java.time.Instant;

public record ResumeUploadResult(
        String resumeS3Key,
        String fileName,
        long sizeBytes,
        String contentType,
        Instant uploadedAt
) {
}
