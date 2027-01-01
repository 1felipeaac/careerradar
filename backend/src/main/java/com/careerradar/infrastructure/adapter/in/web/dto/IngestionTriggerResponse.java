package com.careerradar.infrastructure.adapter.in.web.dto;

import com.careerradar.application.dto.IngestionSummary;
import com.careerradar.application.dto.SourceIngestionResult;

import java.time.Instant;
import java.util.List;

public record IngestionTriggerResponse(
        String correlationId,
        Instant startedAt,
        Instant finishedAt,
        int totalFetched,
        int totalIngested,
        int totalDuplicatesSkipped,
        int totalSkippedClosedOrExpired,
        int totalFailed,
        List<SourceBreakdown> sources
) {
    public static IngestionTriggerResponse from(IngestionSummary summary) {
        List<SourceBreakdown> breakdown = summary.bySource().stream()
                .map(SourceBreakdown::from)
                .toList();
        return new IngestionTriggerResponse(
                summary.correlationId(),
                summary.startedAt(),
                summary.finishedAt(),
                summary.totalFetched(),
                summary.totalIngested(),
                summary.totalDuplicatesSkipped(),
                summary.totalSkippedClosedOrExpired(),
                summary.totalFailed(),
                breakdown
        );
    }

    public record SourceBreakdown(
            String source,
            String market,
            int fetched,
            int ingested,
            int duplicatesSkipped,
            int skippedClosedOrExpired,
            int failed,
            String errorMessage
    ) {
        static SourceBreakdown from(SourceIngestionResult result) {
            return new SourceBreakdown(
                    result.source(),
                    result.market().name(),
                    result.fetched(),
                    result.ingested(),
                    result.duplicatesSkipped(),
                    result.skippedClosedOrExpired(),
                    result.failed(),
                    result.errorMessage()
            );
        }
    }
}
