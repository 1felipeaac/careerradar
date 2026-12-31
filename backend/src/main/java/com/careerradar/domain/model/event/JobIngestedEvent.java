package com.careerradar.domain.model.event;

import com.careerradar.domain.exception.InvalidDomainValueException;
import com.careerradar.domain.model.vo.JobFingerprint;
import com.careerradar.domain.model.vo.JobMarket;

import java.time.Instant;
import java.util.UUID;

/**
 * Domain event published when a new, deduplicated JobPosting is ingested.
 */
public record JobIngestedEvent(
        UUID jobPostingId,
        JobFingerprint fingerprint,
        JobMarket market,
        String source,
        Instant occurredAt,
        String correlationId
) {
    public JobIngestedEvent {
        if (jobPostingId == null) {
            throw new InvalidDomainValueException("JobIngestedEvent jobPostingId must not be null");
        }
        if (fingerprint == null) {
            throw new InvalidDomainValueException("JobIngestedEvent fingerprint must not be null");
        }
        if (market == null) {
            throw new InvalidDomainValueException("JobIngestedEvent market must not be null");
        }
        if (source == null || source.isBlank()) {
            throw new InvalidDomainValueException("JobIngestedEvent source must not be null or blank");
        }
        if (occurredAt == null) {
            throw new InvalidDomainValueException("JobIngestedEvent occurredAt must not be null");
        }
    }
}
