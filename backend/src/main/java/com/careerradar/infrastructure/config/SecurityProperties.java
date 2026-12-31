package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.util.List;

@ConfigurationProperties(prefix = "careerradar.security")
public record SecurityProperties(
        @DefaultValue Cors cors
) {
    public record Cors(
            @DefaultValue("http://localhost:5173") List<String> allowedOrigins
    ) {
        public List<String> normalizedAllowedOrigins() {
            if (allowedOrigins == null || allowedOrigins.isEmpty()) {
                return List.of("http://localhost:5173");
            }
            return allowedOrigins.stream()
                    .filter(origin -> origin != null && !origin.isBlank())
                    .map(String::trim)
                    .toList();
        }
    }
}
