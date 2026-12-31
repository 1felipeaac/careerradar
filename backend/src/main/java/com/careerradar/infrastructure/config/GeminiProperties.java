package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.Locale;

@ConfigurationProperties(prefix = "careerradar.ai.gemini")
public record GeminiProperties(
        @DefaultValue("https://generativelanguage.googleapis.com") String baseUrl,
        @DefaultValue("") String apiKey,
        @DefaultValue("gemini-helium") String model,
        @DefaultValue("5s") Duration connectTimeout,
        @DefaultValue("30s") Duration readTimeout,
        @DefaultValue("0.1") double temperature,
        @DefaultValue("2048") int maxOutputTokens
) {
    public GeminiProperties {
        validateModel(model);
    }

    public static void validateModel(String model) {
        if (model == null || model.isBlank()) {
            throw new IllegalArgumentException("Gemini model must not be null or blank");
        }
        String normalized = model.trim().toLowerCase(Locale.ROOT);
        if (normalized.startsWith("gemini-2.5")
                || normalized.startsWith("gemini-2.0")
                || normalized.startsWith("gemini-1.5")
                || normalized.startsWith("gemini-1.0")
                || normalized.equals("gemini-pro")
                || normalized.equals("gemini-4-argon")) {
            throw new IllegalArgumentException(
                    "Legacy deprecated Gemini model is forbidden: '" + model + "'. Use a current model such as 'gemini-helium'."
            );
        }
    }
}
