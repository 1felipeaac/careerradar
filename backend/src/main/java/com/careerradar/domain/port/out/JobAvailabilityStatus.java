package com.careerradar.domain.port.out;

/**
 * Live remote availability state of a job posting on its originating source or URL.
 */
public enum JobAvailabilityStatus {
    /** Confirmed open/active on the remote source. */
    OPEN,
    /** Confirmed closed, filled, deleted, or expired (e.g., HTTP 404/410, GitHub state=closed, closed banner). */
    CLOSED,
    /** Could not be reliably verified (e.g., WAF 403, rate limit 429, 5xx, timeout). Callers fail-open. */
    UNKNOWN
}
