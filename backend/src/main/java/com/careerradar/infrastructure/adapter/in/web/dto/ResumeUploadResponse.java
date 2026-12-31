package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.ResumeUploadResult;

import java.time.Instant;

public record ResumeUploadResponse(
        String resumeS3Key,
        String fileName,
        long sizeBytes,
        String contentType,
        Instant uploadedAt
) {
    public static ResumeUploadResponse from(ResumeUploadResult result) {
        return new ResumeUploadResponse(
                result.resumeS3Key(),
                result.fileName(),
                result.sizeBytes(),
                result.contentType(),
                result.uploadedAt()
        );
    }
}
