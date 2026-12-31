package com.careerradar.domain.model.event;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.JobMarket;
import com.careerradar.domain.model.vo.MatchScore;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when a JobPosting exceeds a candidate's match alert threshold.
 */
public record HighMatchFoundEvent(
        UUID matchEvaluationId,
        UUID jobPostingId,
        UUID candidateProfileId,
        JobMarket market,
        MatchScore totalScore,
        Instant occurredAt,
        String correlationId
) {
    public HighMatchFoundEvent {
        if (matchEvaluationId == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent matchEvaluationId must not be null");
        }
        if (jobPostingId == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent jobPostingId must not be null");
        }
        if (candidateProfileId == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent candidateProfileId must not be null");
        }
        if (market == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent market must not be null");
        }
        if (totalScore == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent totalScore must not be null");
        }
        if (occurredAt == null) {
            throw new InvalidDomainValueException("HighMatchFoundEvent occurredAt must not be null");
        }
    }
}
