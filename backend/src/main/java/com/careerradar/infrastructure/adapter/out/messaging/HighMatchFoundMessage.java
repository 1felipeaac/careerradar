package com.careerradar.infrastructure.adapter.out.messaging;

import com.careerradar.domain.model.event.HighMatchFoundEvent;

import java.time.Instant;
import java.util.UUID;

public record HighMatchFoundMessage(
        UUID matchEvaluationId,
        UUID jobPostingId,
        UUID candidateProfileId,
        String market,
        int totalScore,
        Instant occurredAt,
        String correlationId
) {
    public static HighMatchFoundMessage from(HighMatchFoundEvent event) {
        return new HighMatchFoundMessage(
                event.matchEvaluationId(),
                event.jobPostingId(),
                event.candidateProfileId(),
                event.market().name(),
                event.totalScore().value(),
                event.occurredAt(),
                event.correlationId()
        );
    }
}
