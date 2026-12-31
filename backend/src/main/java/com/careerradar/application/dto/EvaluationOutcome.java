package com.careerradar.application.dto;

import com.careerradar.domain.model.vo.JobStatus;

import java.util.UUID;

/**
 * Summary outcome returned by EvaluateJobMatchUseCase for a processed JobPosting.
 */
public record EvaluationOutcome(
        UUID jobPostingId,
        JobStatus finalStatus,
        int profilesEvaluated,
        int profilesRejectedByPrefilter,
        int highMatchesPublished
) {
}
