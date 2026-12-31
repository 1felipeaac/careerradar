package com.careerradar.infrastructure.adapter.out.ai;

/**
 * Signals a transient AI provider failure (timeouts, 429, 5xx, network errors) that is eligible for retry.
 */
public class AiTransientException extends RuntimeException {

    public AiTransientException(String message) {
        super(message);
    }

    public AiTransientException(String message, Throwable cause) {
        super(message, cause);
    }
}
