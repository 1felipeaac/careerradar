package com.careerradar.infrastructure.adapter.out.alert;

/**
 * Retryable exception thrown when delivering an alert fails due to a transient network/API error.
 */
public class AlertDeliveryException extends RuntimeException {

    public AlertDeliveryException(String message, Throwable cause) {
        super(message, cause);
    }

    public AlertDeliveryException(String message) {
        super(message);
    }
}
