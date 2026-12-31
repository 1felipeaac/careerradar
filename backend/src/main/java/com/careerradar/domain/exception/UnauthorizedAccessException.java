package com.careerradar.domain.exception;

public final class UnauthorizedAccessException extends DomainException {

    public static final String ERROR_CODE = "UNAUTHORIZED_ACCESS";

    public UnauthorizedAccessException(String resourceName) {
        super(ERROR_CODE, "Authenticated user is not authorized to access " + resourceName);
    }
}
