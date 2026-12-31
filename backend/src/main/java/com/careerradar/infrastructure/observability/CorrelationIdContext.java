package com.careerradar.infrastructure.observability;

import org.slf4j.MDC;

import java.util.UUID;

/**
 * Shared correlationId constants and sanitization helpers for HTTP and RabbitMQ MDC propagation.
 */
public final class CorrelationIdContext {

    public static final String HEADER_NAME = "X-Correlation-Id";
    public static final String MDC_KEY = "correlationId";
    private static final int MAX_LENGTH = 128;

    private CorrelationIdContext() {
    }

    public static String resolveOrGenerate(String... candidates) {
        if (candidates != null) {
            for (String candidate : candidates) {
                String sanitized = sanitize(candidate);
                if (sanitized != null) {
                    return sanitized;
                }
            }
        }
        return UUID.randomUUID().toString();
    }

    public static String currentOrGenerate() {
        return resolveOrGenerate(MDC.get(MDC_KEY));
    }

    public static String sanitize(String raw) {
        if (raw == null) {
            return null;
        }
        StringBuilder cleaned = new StringBuilder(Math.min(raw.length(), MAX_LENGTH));
        for (int i = 0; i < raw.length() && cleaned.length() < MAX_LENGTH; i++) {
            char ch = raw.charAt(i);
            if (ch >= 0x20 && ch != 0x7F) {
                cleaned.append(ch);
            }
        }
        String trimmed = cleaned.toString().trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static void restore(String previousValue) {
        if (previousValue == null || previousValue.isBlank()) {
            MDC.remove(MDC_KEY);
        } else {
            MDC.put(MDC_KEY, previousValue);
        }
    }
}
