package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.ManualEvaluationResult;

import java.util.UUID;

public record ManualJobEvaluationResponse(
        UUID jobPostingId,
        String jobStatus,
        String outcome,
        String prefilterRejectionReason,
        boolean highMatchPublished,
        MatchEvaluationResponse matchEvaluation
) {
    public static ManualJobEvaluationResponse from(ManualEvaluationResult result) {
        return new ManualJobEvaluationResponse(
                result.jobPostingId(),
                result.jobStatus().name(),
                result.outcome().name(),
                result.prefilterRejectionReason(),
                result.highMatchPublished(),
                MatchEvaluationResponse.from(result.evaluation())
        );
    }
}
