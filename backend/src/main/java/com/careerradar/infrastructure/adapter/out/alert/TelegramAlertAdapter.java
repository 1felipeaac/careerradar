package com.careerradar.infrastructure.adapter.out.alert;

import com.careerradar.domain.model.entity.CandidateProfile;
import com.careerradar.domain.model.entity.JobPosting;
import com.careerradar.domain.model.entity.MatchEvaluation;
import com.careerradar.domain.port.out.AlertNotificationPort;
import com.careerradar.infrastructure.config.AlertProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Sends high-match alerts through the Telegram Bot API (sendMessage).
 */
public class TelegramAlertAdapter implements AlertNotificationPort {

    private static final Logger log = LoggerFactory.getLogger(TelegramAlertAdapter.class);

    private final RestClient restClient;
    private final AlertProperties.Telegram properties;

    public TelegramAlertAdapter(RestClient restClient, AlertProperties.Telegram properties) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public void sendHighMatchAlert(JobPosting jobPosting, MatchEvaluation evaluation, CandidateProfile profile) {
        String message = HighMatchAlertMessageFormatter.format(jobPosting, evaluation);
        TelegramSendMessagePayload payload = new TelegramSendMessagePayload(
                properties.chatId(),
                message,
                true
        );

        try {
            restClient.post()
                    .uri("/bot" + properties.botToken().trim() + "/sendMessage")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();

            log.info("Telegram high-match alert sent for job {} (score={}, candidate={})",
                    jobPosting.getId(), evaluation.getTotalScore().value(), profile.getId());
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 429 || status >= 500) {
                throw new AlertDeliveryException(
                        "Transient Telegram Bot API error (HTTP %d): %s".formatted(status, ex.getResponseBodyAsString()),
                        ex
                );
            }
            throw new IllegalStateException(
                    "Non-retryable Telegram Bot API error (HTTP %d): %s".formatted(status, ex.getResponseBodyAsString()),
                    ex
            );
        } catch (ResourceAccessException ex) {
            throw new AlertDeliveryException("Network timeout/error calling Telegram Bot API", ex);
        }
    }

    record TelegramSendMessagePayload(
            String chat_id,
            String text,
            boolean disable_web_page_preview
    ) {
    }
}
