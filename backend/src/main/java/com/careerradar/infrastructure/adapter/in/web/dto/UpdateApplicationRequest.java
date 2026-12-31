package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.vo.ApplicationStatus;
import jakarta.validation.constraints.Size;

public record UpdateApplicationRequest(
        ApplicationStatus status,

        @Size(max = 4000, message = "notes must be at most 4000 characters")
        String notes
) {
}
