package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;

/**
 * Immutable job-to-candidate match score strictly bounded between 0 and 100.
 */
public record MatchScore(int value) {

    public static final int MIN_VALUE = 0;
    public static final int MAX_VALUE = 100;
    public static final int DEFAULT_HIGH_MATCH_THRESHOLD = 75;

    public MatchScore {
        if (value < MIN_VALUE || value > MAX_VALUE) {
            throw new InvalidDomainValueException(
                    "MatchScore must be between %d and %d, got: %d".formatted(MIN_VALUE, MAX_VALUE, value)
            );
        }
    }

    public static MatchScore of(int value) {
        return new MatchScore(value);
    }

    public boolean isHighMatch() {
        return isHighMatch(DEFAULT_HIGH_MATCH_THRESHOLD);
    }

    public boolean isHighMatch(int threshold) {
        if (threshold < MIN_VALUE || threshold > MAX_VALUE) {
            throw new InvalidDomainValueException(
                    "Match threshold must be between %d and %d, got: %d".formatted(MIN_VALUE, MAX_VALUE, threshold)
            );
        }
        return value >= threshold;
    }
}
