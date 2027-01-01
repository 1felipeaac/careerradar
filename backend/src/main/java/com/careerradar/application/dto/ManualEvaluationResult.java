package com.careerradar.application.dto;

import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.model.vo.JobStatus;

import java.util.UUID;

/**
 * Outcome returned by manual single-job match evaluation for an authenticated candidate.
 */
public record ManualEvaluationResult(
        UUID jobPostingId,
        JobStatus jobStatus,
        Outcome outcome,
        String prefilterRejectionReason,
        boolean highMatchPublished,
        MatchEvaluation evaluation
) {
    public enum Outcome {
        EVALUATED,
        ALREADY_EVALUATED,
        REJECTED_PREFILTER
    }
}
