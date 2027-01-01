package com.careerradar.application.dto;

import com.careerradar.domain.model.vo.JobMarket;

public record SourceIngestionResult(
        String source,
        JobMarket market,
        int fetched,
        int ingested,
        int duplicatesSkipped,
        int skippedClosedOrExpired,
        int failed,
        String errorMessage
) {
}
