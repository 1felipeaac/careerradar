package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.vo.ApplicationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateApplicationRequest(
        @NotNull(message = "jobPostingId is required")
        UUID jobPostingId,

        ApplicationStatus status,

        @Size(max = 4000, message = "notes must be at most 4000 characters")
        String notes
) {
}
