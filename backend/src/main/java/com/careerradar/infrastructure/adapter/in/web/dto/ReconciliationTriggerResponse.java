package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.ReconciliationSummary;

import java.time.Instant;

public record ReconciliationTriggerResponse(
        String correlationId,
        Instant startedAt,
        Instant finishedAt,
        int totalChecked,
        int totalArchived,
        int archivedByValidityPolicy,
        int archivedByLiveCheck,
        int stillOpen,
        int unverified,
        int failed
) {
    public static ReconciliationTriggerResponse from(ReconciliationSummary summary) {
        return new ReconciliationTriggerResponse(
                summary.correlationId(),
                summary.startedAt(),
                summary.finishedAt(),
                summary.totalChecked(),
                summary.totalArchived(),
                summary.archivedByValidityPolicy(),
                summary.archivedByLiveCheck(),
                summary.stillOpen(),
                summary.unverified(),
                summary.failed()
        );
    }
}
