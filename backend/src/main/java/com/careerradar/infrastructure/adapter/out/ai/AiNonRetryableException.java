package com.careerradar.infrastructure.adapter.out.ai;

/**
 * Signals an unrecoverable AI integration error (e.g., invalid API key, 400/401/403) that must not be retried.
 */
public class AiNonRetryableException extends RuntimeException {

    public AiNonRetryableException(String message) {
        super(message);
    }

    public AiNonRetryableException(String message, Throwable cause) {
        super(message, cause);
    }
}
