package com.careerradar.application.dto;

/**
 * Summary outcome returned by manual batch match evaluation for an authenticated candidate.
 */
public record BatchEvaluationSummary(
        String correlationId,
        int totalProcessed,
        int evaluated,
        int alreadyEvaluated,
        int rejectedByPrefilter,
        int highMatchesPublished,
        int failed
) {
}
