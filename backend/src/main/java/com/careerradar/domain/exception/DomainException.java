package com.careerradar.domain.exception;

/**
 * Base sealed exception for all CareerRadar domain rule violations.
 * Mapped to RFC 7807 ProblemDetail in the infrastructure web layer.
 */
public sealed abstract class DomainException extends RuntimeException
        permits InvalidDomainValueException,
                EntityNotFoundException,
                DuplicateJobPostingException,
                InvalidStateTransitionException,
                UnauthorizedAccessException {

    private final String errorCode;

    protected DomainException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    protected DomainException(String errorCode, String message, Throwable cause) {
        super(message, cause);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
