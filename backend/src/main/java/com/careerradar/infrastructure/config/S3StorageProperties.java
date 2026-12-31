package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "careerradar.storage.s3")
public record S3StorageProperties(
        String endpoint,
        String region,
        String bucket,
        String accessKey,
        String secretKey,
        boolean pathStyleAccess
) {
    public S3StorageProperties {
        endpoint = endpoint == null ? "" : endpoint.trim();
        region = (region == null || region.isBlank()) ? "us-east-1" : region.trim();
        bucket = (bucket == null || bucket.isBlank()) ? "career-radar" : bucket.trim();
        accessKey = accessKey == null ? "" : accessKey.trim();
        secretKey = secretKey == null ? "" : secretKey.trim();
    }
}
