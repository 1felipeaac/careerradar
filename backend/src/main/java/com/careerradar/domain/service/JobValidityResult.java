package com.careerradar.domain.service;

import com.careerradar.domain.exception.InvalidDomainValueException;

/**
 * Result of validating whether a job listing or persisted posting is still open and fresh.
 */
public record JobValidityResult(
        boolean valid,
        Category reasonCategory,
        String rejectionReason
) {
    public enum Category {
        CLOSED_LABEL,
        CLOSED_TEXT,
        EXPIRED_AGE
    }

    public JobValidityResult {
        if (valid) {
            reasonCategory = null;
            rejectionReason = null;
        } else {
            if (reasonCategory == null) {
                throw new InvalidDomainValueException("Invalid JobValidityResult must specify a reasonCategory");
            }
            if (rejectionReason == null || rejectionReason.isBlank()) {
                throw new InvalidDomainValueException("Invalid JobValidityResult must include a non-blank rejectionReason");
            }
            rejectionReason = rejectionReason.trim();
        }
    }

    public static JobValidityResult accepted() {
        return new JobValidityResult(true, null, null);
    }

    public static JobValidityResult invalid(Category category, String reason) {
        return new JobValidityResult(false, category, reason);
    }
}
