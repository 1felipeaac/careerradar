package com.careerradar.domain.port.out;

/**
 * Result of checking whether a job posting is still live on its remote source/URL.
 */
public record JobAvailabilityCheckResult(
        JobAvailabilityStatus status,
        String reason
) {
    public JobAvailabilityCheckResult {
        status = status != null ? status : JobAvailabilityStatus.UNKNOWN;
    }

    public static JobAvailabilityCheckResult open() {
        return new JobAvailabilityCheckResult(JobAvailabilityStatus.OPEN, null);
    }

    public static JobAvailabilityCheckResult closed(String reason) {
        return new JobAvailabilityCheckResult(JobAvailabilityStatus.CLOSED, reason);
    }

    public static JobAvailabilityCheckResult unknown(String reason) {
        return new JobAvailabilityCheckResult(JobAvailabilityStatus.UNKNOWN, reason);
    }

    public boolean isClosed() {
        return status == JobAvailabilityStatus.CLOSED;
    }
}
