package com.careerradar.application.dto;

import java.time.Instant;
import java.util.List;

public record IngestionSummary(
        String correlationId,
        Instant startedAt,
        Instant finishedAt,
        int totalFetched,
        int totalIngested,
        int totalDuplicatesSkipped,
        int totalSkippedClosedOrExpired,
        int totalFailed,
        List<SourceIngestionResult> bySource
) {
    public IngestionSummary {
        bySource = bySource != null ? List.copyOf(bySource) : List.of();
    }
}
