package com.careerradar.infrastructure.config;

import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.infrastructure.adapter.out.alert.EmailAlertAdapter;
import com.careerradar.infrastructure.adapter.out.alert.LoggingAlertAdapter;
import com.careerradar.infrastructure.adapter.out.alert.TelegramAlertAdapter;
import com.careerradar.infrastructure.adapter.out.alert.WhatsAppAlertAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Properties;

@Configuration
public class AlertConfig {

    private static final Logger log = LoggerFactory.getLogger(AlertConfig.class);

    @Bean
    public AlertNotificationPort alertNotificationPort(
            RestClient.Builder restClientBuilder,
            AlertProperties alertProperties
    ) {
        AlertProperties.AlertProvider provider = alertProperties.provider() != null
                ? alertProperties.provider()
                : AlertProperties.AlertProvider.EMAIL;

        return switch (provider) {
            case EMAIL -> buildEmailAdapter(alertProperties.email());
            case WHATSAPP -> buildWhatsAppAdapter(restClientBuilder, alertProperties.whatsapp());
            case TELEGRAM -> buildTelegramAdapter(restClientBuilder, alertProperties.telegram());
            case LOG -> {
                log.info("Alert provider explicitly set to LOG; using LoggingAlertAdapter");
                yield new LoggingAlertAdapter();
            }
        };
    }

    private AlertNotificationPort buildEmailAdapter(AlertProperties.Email email) {
        if (email == null || !email.isConfigured()) {
            log.info("Alert provider is EMAIL but ALERT_EMAIL_HOST/ALERT_EMAIL_FROM are not configured; using LoggingAlertAdapter fallback");
            return new LoggingAlertAdapter();
        }

        JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
        mailSender.setHost(email.host().trim());
        mailSender.setPort(email.port());
        mailSender.setDefaultEncoding(StandardCharsets.UTF_8.name());

        boolean hasUsername = email.username() != null && !email.username().isBlank();
        if (hasUsername) {
            mailSender.setUsername(email.username().trim());
            mailSender.setPassword(email.password() != null ? email.password() : "");
        }

        Properties javaMailProps = mailSender.getJavaMailProperties();
        javaMailProps.put("mail.transport.protocol", "smtp");
        javaMailProps.put("mail.smtp.auth", String.valueOf(email.smtpAuth() && hasUsername));
        javaMailProps.put("mail.smtp.starttls.enable", String.valueOf(email.starttlsEnable()));
        javaMailProps.put("mail.smtp.connectiontimeout", String.valueOf(email.connectTimeout().toMillis()));
        javaMailProps.put("mail.smtp.timeout", String.valueOf(email.readTimeout().toMillis()));
        javaMailProps.put("mail.smtp.writetimeout", String.valueOf(email.readTimeout().toMillis()));

        log.info("Configured EmailAlertAdapter for high-match notifications (host={}, port={}, from={})",
                email.host(), email.port(), email.from());
        return new EmailAlertAdapter(mailSender, email);
    }

    private AlertNotificationPort buildWhatsAppAdapter(
            RestClient.Builder restClientBuilder,
            AlertProperties.WhatsApp whatsapp
    ) {
        if (whatsapp == null || !whatsapp.isConfigured()) {
            log.info("Alert provider is WHATSAPP but WHATSAPP_ACCESS_TOKEN/WHATSAPP_PHONE_NUMBER_ID/WHATSAPP_RECIPIENT_PHONE are not configured; using LoggingAlertAdapter fallback");
            return new LoggingAlertAdapter();
        }

        RestClient whatsAppRestClient = buildRestClient(
                restClientBuilder,
                whatsapp.baseUrl(),
                whatsapp.connectTimeout(),
                whatsapp.readTimeout()
        );

        log.info("Configured WhatsAppAlertAdapter for high-match notifications (baseUrl={}, apiVersion={}, mode={})",
                whatsapp.baseUrl(), whatsapp.apiVersion(), whatsapp.usesTemplate() ? "template" : "text");
        return new WhatsAppAlertAdapter(whatsAppRestClient, whatsapp);
    }

    private AlertNotificationPort buildTelegramAdapter(
            RestClient.Builder restClientBuilder,
            AlertProperties.Telegram telegram
    ) {
        if (telegram == null || !telegram.isConfigured()) {
            log.info("Alert provider is TELEGRAM but TELEGRAM_BOT_TOKEN/TELEGRAM_CHAT_ID are not configured; using LoggingAlertAdapter fallback");
            return new LoggingAlertAdapter();
        }

        RestClient telegramRestClient = buildRestClient(
                restClientBuilder,
                telegram.baseUrl(),
                telegram.connectTimeout(),
                telegram.readTimeout()
        );

        log.info("Configured TelegramAlertAdapter for high-match notifications (baseUrl={})", telegram.baseUrl());
        return new TelegramAlertAdapter(telegramRestClient, telegram);
    }

    private static RestClient buildRestClient(
            RestClient.Builder restClientBuilder,
            String baseUrl,
            Duration connectTimeout,
            Duration readTimeout
    ) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout((int) connectTimeout.toMillis());
        requestFactory.setReadTimeout((int) readTimeout.toMillis());

        return restClientBuilder
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }
}
