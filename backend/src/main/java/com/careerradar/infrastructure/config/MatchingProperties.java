package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "careerradar.matching")
public record MatchingProperties(
        @DefaultValue Prefilter prefilter,
        @DefaultValue("75") int defaultHighMatchThreshold,
        @DefaultValue Consumer consumer
) {

    public record Prefilter(
            @DefaultValue("0.25") double minSkillOverlapRatio,
            @DefaultValue("1") int minMatchedSkills
    ) {
    }

    public record Consumer(
            @DefaultValue("true") boolean enabled,
            @DefaultValue Retry retry
    ) {
    }

    public record Retry(
            @DefaultValue("3") int maxAttempts,
            @DefaultValue("1000") long initialIntervalMs,
            @DefaultValue("2.0") double multiplier,
            @DefaultValue("10000") long maxIntervalMs
    ) {
    }
}
