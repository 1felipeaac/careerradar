package com.careerradar.domain.exception;

public final class InvalidStateTransitionException extends DomainException {

    public static final String ERROR_CODE = "INVALID_STATE_TRANSITION";

    public InvalidStateTransitionException(String entityName, Object fromState, Object toState) {
        super(ERROR_CODE, "Invalid state transition for %s from %s to %s".formatted(entityName, fromState, toState));
    }
}
