package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Immutable monetary salary range using BigDecimal (scale 2) and explicit Currency.
 * Never uses floating-point numbers.
 */
public record SalaryRange(BigDecimal min, BigDecimal max, Currency currency) {

    public SalaryRange {
        if (currency == null) {
            throw new InvalidDomainValueException("Salary currency must not be null");
        }
        if (min == null && max == null) {
            throw new InvalidDomainValueException("At least one salary bound (min or max) must be provided");
        }
        if (min != null && min.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidDomainValueException("Minimum salary must not be negative");
        }
        if (max != null && max.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidDomainValueException("Maximum salary must not be negative");
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new InvalidDomainValueException("Minimum salary (%s) cannot be greater than maximum salary (%s)"
                    .formatted(min, max));
        }
        min = min != null ? min.setScale(2, RoundingMode.HALF_UP) : null;
        max = max != null ? max.setScale(2, RoundingMode.HALF_UP) : null;
    }

    public static SalaryRange of(BigDecimal min, BigDecimal max, Currency currency) {
        return new SalaryRange(min, max, currency);
    }

    public static SalaryRange ofMinimum(BigDecimal min, Currency currency) {
        return new SalaryRange(min, null, currency);
    }

    public static SalaryRange ofMaximum(BigDecimal max, Currency currency) {
        return new SalaryRange(null, max, currency);
    }

    public boolean meetsMinimum(BigDecimal targetMinimum) {
        if (targetMinimum == null) {
            return true;
        }
        if (targetMinimum.compareTo(BigDecimal.ZERO) < 0) {
            throw new InvalidDomainValueException("Target minimum salary must not be negative");
        }
        BigDecimal upperReference = max != null ? max : min;
        return upperReference.compareTo(targetMinimum) >= 0;
    }
}
