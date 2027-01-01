package com.careerradar.application.dto;

import java.time.Instant;

/**
 * Summary of an expired/closed job reconciliation sweep over persisted active postings.
 */
public record ReconciliationSummary(
        String correlationId,
        Instant startedAt,
        Instant finishedAt,
        int totalChecked,
        int archivedByValidityPolicy,
        int archivedByLiveCheck,
        int stillOpen,
        int unverified,
        int failed
) {
    public int totalArchived() {
        return archivedByValidityPolicy + archivedByLiveCheck;
    }
}
