package com.careerradar.domain.port.out;

/**
 * Outbound port that verifies whether a job listing is still open at its remote source or URL.
 */
public interface JobAvailabilityVerifierPort {

    JobAvailabilityVerifierPort NO_OP = (source, externalId, sourceUrl) -> JobAvailabilityCheckResult.open();

    JobAvailabilityCheckResult checkAvailability(String source, String externalId, String sourceUrl);
}
