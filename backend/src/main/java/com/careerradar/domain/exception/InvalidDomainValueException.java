package com.careerradar.domain.exception;

public final class InvalidDomainValueException extends DomainException {

    public static final String ERROR_CODE = "INVALID_DOMAIN_VALUE";

    public InvalidDomainValueException(String message) {
        super(ERROR_CODE, message);
    }

    public InvalidDomainValueException(String message, Throwable cause) {
        super(ERROR_CODE, message, cause);
    }
}
