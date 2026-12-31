package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.domain.model.entity.MatchEvaluation;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MatchEvaluationResponse(
        UUID id,
        int totalScore,
        int stackScore,
        int seniorityDomainScore,
        int eligibilitySalaryScore,
        Integer englishViabilityScore,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> redFlags,
        List<String> tailoringSuggestions,
        String summary,
        String aiModelUsed,
        boolean alertSent,
        Instant evaluatedAt
) {
    public static MatchEvaluationResponse from(MatchEvaluation evaluation) {
        if (evaluation == null) {
            return null;
        }
        return new MatchEvaluationResponse(
                evaluation.getId(),
                evaluation.getTotalScore().value(),
                evaluation.getStackScore().value(),
                evaluation.getSeniorityDomainScore().value(),
                evaluation.getEligibilitySalaryScore().value(),
                evaluation.getEnglishViabilityScore() != null ? evaluation.getEnglishViabilityScore().value() : null,
                evaluation.getMatchedSkills(),
                evaluation.getMissingSkills(),
                evaluation.getRedFlags(),
                evaluation.getTailoringSuggestions(),
                evaluation.getSummary(),
                evaluation.getAiModelUsed(),
                evaluation.isAlertSent(),
                evaluation.getEvaluatedAt()
        );
    }
}
