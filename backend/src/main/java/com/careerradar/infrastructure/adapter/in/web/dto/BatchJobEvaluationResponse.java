package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.BatchEvaluationSummary;

public record BatchJobEvaluationResponse(
        String correlationId,
        int totalProcessed,
        int evaluated,
        int alreadyEvaluated,
        int rejectedByPrefilter,
        int highMatchesPublished,
        int failed
) {
    public static BatchJobEvaluationResponse from(BatchEvaluationSummary summary) {
        return new BatchJobEvaluationResponse(
                summary.correlationId(),
                summary.totalProcessed(),
                summary.evaluated(),
                summary.alreadyEvaluated(),
                summary.rejectedByPrefilter(),
                summary.highMatchesPublished(),
                summary.failed()
        );
    }
}
