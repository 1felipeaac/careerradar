package com.careerradar.domain.model.vo;

import com.careerradar.domain.exception.InvalidDomainValueException;

import java.util.Locale;

/**
 * Supported salary currencies for multi-market job tracking.
 */
public enum Currency {
    BRL,
    USD,
    EUR;

    public static Currency fromCode(String code) {
        if (code == null || code.isBlank()) {
            throw new InvalidDomainValueException("Currency code must not be null or blank");
        }
        try {
            return Currency.valueOf(code.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new InvalidDomainValueException("Unsupported currency code: " + code, ex);
        }
    }

    public java.util.Currency toJavaCurrency() {
        return java.util.Currency.getInstance(name());
    }
}
