package com.careerradar.infrastructure.adapter.out.messaging;

import com.careerradar.domain.model.event.JobIngestedEvent;

import java.time.Instant;
import java.util.UUID;

public record JobIngestedMessage(
        UUID jobPostingId,
        String fingerprint,
        String market,
        String source,
        Instant occurredAt,
        String correlationId
) {
    public static JobIngestedMessage from(JobIngestedEvent event) {
        return new JobIngestedMessage(
                event.jobPostingId(),
                event.fingerprint().value(),
                event.market().name(),
                event.source(),
                event.occurredAt(),
                event.correlationId()
        );
    }
}
