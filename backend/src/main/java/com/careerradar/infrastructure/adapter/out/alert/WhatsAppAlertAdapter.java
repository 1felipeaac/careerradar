package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.infrastructure.config.AlertProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;

/**
 * Sends high-match alerts via Meta WhatsApp Business Cloud API (POST /{apiVersion}/{phoneNumberId}/messages).
 * Supports both free-form text messages and pre-approved WhatsApp message templates.
 */
public class WhatsAppAlertAdapter implements AlertNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(WhatsAppAlertAdapter.class);

    private final RestClient restClient;
    private final AlertProperties.WhatsApp properties;

    public WhatsAppAlertAdapter(RestClient restClient, AlertProperties.WhatsApp properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public void sendHighMatchAlert(JobPosting jobPosting, MatchEvaluation evaluation, CandidateProfile profile) {
        Object payload = properties.usesTemplate()
                ? buildTemplatePayload(jobPosting, evaluation)
                : buildTextPayload(jobPosting, evaluation);

        String uri = "/%s/%s/messages".formatted(
                properties.apiVersion().trim(),
                properties.phoneNumberId().trim()
        );

        try {
            restClient.post()
                    .uri(uri)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.accessToken().trim())
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("WhatsApp high-match alert sent for job {} (score={}, candidate={}, mode={})",
                    jobPosting.getId(),
                    evaluation.getTotalScore().value(),
                    profile.getId(),
                    properties.usesTemplate() ? "template" : "text");
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 429 || status >= 500) {
                throw new AlertDeliveryException(
                        "Transient WhatsApp Cloud API error (HTTP %d): %s".formatted(status, ex.getResponseBodyAsString()),
                        ex
                );
            }
            throw new IllegalStateException(
                    "Non-retryable WhatsApp Cloud API error (HTTP %d): %s".formatted(status, ex.getResponseBodyAsString()),
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new AlertDeliveryException("Network timeout/error calling WhatsApp Cloud API", ex);
        }
    }

    private WhatsAppTextMessagePayload buildTextPayload(JobPosting jobPosting, MatchEvaluation evaluation) {
        String message = HighMatchAlertMessageFormatter.format(jobPosting, evaluation);
        return new WhatsAppTextMessagePayload(
                "whatsapp",
                "individual",
                properties.recipientPhoneNumber().trim(),
                "text",
                new WhatsAppTextBody(false, message)
        );
    }

    private WhatsAppTemplateMessagePayload buildTemplatePayload(JobPosting jobPosting, MatchEvaluation evaluation) {
        List<WhatsAppTemplateParameter> bodyParameters = List.of(
                new WhatsAppTemplateParameter("text", HighMatchAlertMessageFormatter.marketBadge(jobPosting.getMarket())),
                new WhatsAppTemplateParameter("text", jobPosting.getCompany()),
                new WhatsAppTemplateParameter("text", jobPosting.getTitle()),
                new WhatsAppTemplateParameter("text", evaluation.getTotalScore().value() + "/100"),
                new WhatsAppTemplateParameter("text", jobPosting.getSourceUrl())
        );

        return new WhatsAppTemplateMessagePayload(
                "whatsapp",
                "individual",
                properties.recipientPhoneNumber().trim(),
                "template",
                new WhatsAppTemplate(
                        properties.templateName().trim(),
                        new WhatsAppTemplateLanguage(properties.templateLanguage().trim()),
                        List.of(new WhatsAppTemplateComponent("body", bodyParameters))
                )
        );
    }

    record WhatsAppTextMessagePayload(
            String messaging_product,
            String recipient_type,
            String to,
            String type,
            WhatsAppTextBody text
    ) {
    }

    record WhatsAppTextBody(
            boolean preview_url,
            String body
    ) {
    }

    record WhatsAppTemplateMessagePayload(
            String messaging_product,
            String recipient_type,
            String to,
            String type,
            WhatsAppTemplate template
    ) {
    }

    record WhatsAppTemplate(
            String name,
            WhatsAppTemplateLanguage language,
            List<WhatsAppTemplateComponent> components
    ) {
    }

    record WhatsAppTemplateLanguage(String code) {
    }

    record WhatsAppTemplateComponent(
            String type,
            List<WhatsAppTemplateParameter> parameters
    ) {
    }

    record WhatsAppTemplateParameter(
            String type,
            String text
    ) {
    }
}
