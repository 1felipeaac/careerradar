package com.careerradar.infrastructure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties(prefix = "careerradar.alerts")
public record AlertProperties(
        @DefaultValue("EMAIL") AlertProvider provider,
        @DefaultValue Consumer consumer,
        @DefaultValue Email email,
        @DefaultValue WhatsApp whatsapp,
        @DefaultValue Telegram telegram
) {

    public enum AlertProvider {
        EMAIL,
        WHATSAPP,
        TELEGRAM,
        LOG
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

    public record Email(
            @DefaultValue("") String host,
            @DefaultValue("587") int port,
            @DefaultValue("") String username,
            @DefaultValue("") String password,
            @DefaultValue("true") boolean smtpAuth,
            @DefaultValue("true") boolean starttlsEnable,
            @DefaultValue("no-reply@careerradar.local") String from,
            @DefaultValue("") String toOverride,
            @DefaultValue("[CareerRadar]") String subjectPrefix,
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("10s") Duration readTimeout
    ) {
        public boolean isConfigured() {
            return host != null && !host.isBlank()
                    && from != null && !from.isBlank();
        }
    }

    public record WhatsApp(
            @DefaultValue("https://graph.facebook.com") String baseUrl,
            @DefaultValue("v21.0") String apiVersion,
            @DefaultValue("") String accessToken,
            @DefaultValue("") String phoneNumberId,
            @DefaultValue("") String recipientPhoneNumber,
            @DefaultValue("") String templateName,
            @DefaultValue("pt_BR") String templateLanguage,
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("10s") Duration readTimeout
    ) {
        public boolean isConfigured() {
            return accessToken != null && !accessToken.isBlank()
                    && phoneNumberId != null && !phoneNumberId.isBlank()
                    && recipientPhoneNumber != null && !recipientPhoneNumber.isBlank();
        }

        public boolean usesTemplate() {
            return templateName != null && !templateName.isBlank();
        }
    }

    public record Telegram(
            @DefaultValue("https://api.telegram.org") String baseUrl,
            @DefaultValue("") String botToken,
            @DefaultValue("") String chatId,
            @DefaultValue("5s") Duration connectTimeout,
            @DefaultValue("10s") Duration readTimeout
    ) {
        public boolean isConfigured() {
            return botToken != null && !botToken.isBlank()
                    && chatId != null && !chatId.isBlank();
        }
    }
}
