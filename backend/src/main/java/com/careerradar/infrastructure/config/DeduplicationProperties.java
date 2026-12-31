package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "careerradar.deduplication.redis")
public record DeduplicationProperties(
        String keyPrefix,
        Duration ttl
) {
    public DeduplicationProperties {
        keyPrefix = (keyPrefix == null || keyPrefix.isBlank()) ? "careerradar:job:fingerprint:" : keyPrefix;
        ttl = ttl != null ? ttl : Duration.ofDays(30);
    }
}
