package com.careerradar.domain.exception;

public final class EntityNotFoundException extends DomainException {

    public static final String ERROR_CODE = "ENTITY_NOT_FOUND";

    public EntityNotFoundException(String entityName, Object identifier) {
        super(ERROR_CODE, "%s not found with identifier: %s".formatted(entityName, identifier));
    }
}
