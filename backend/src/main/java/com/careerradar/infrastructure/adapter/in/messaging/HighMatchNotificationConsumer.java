package com.careerradar.infrastructure.adapter.in.messaging;

import com.careerradar.application.usecase.SendHighMatchAlertUseCase;
import com.careerradar.domain.exception.DomainException;
import com.careerradar.infrastructure.adapter.out.alert.AlertDeliveryException;
import com.careerradar.infrastructure.adapter.out.messaging.HighMatchFoundMessage;
import com.careerradar.infrastructure.config.AlertProperties;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import com.careerradar.infrastructure.observability.CorrelationIdContext;
import com.rabbitmq.client.Channel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.retry.backoff.ExponentialBackOffPolicy;
import org.springframework.retry.policy.SimpleRetryPolicy;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * RabbitMQ consumer for jobs.matched.q dispatching high-match notifications
 * with manual ACK, MDC correlationId propagation, transient retries, and DLQ routing.
 */
@Component
public class HighMatchNotificationConsumer {

    public static final String MDC_CORRELATION_ID_KEY = "correlationId";
    private static final String CORRELATION_HEADER = "X-Correlation-Id";

    private static final Logger log = LoggerFactory.getLogger(HighMatchNotificationConsumer.class);

    private final SendHighMatchAlertUseCase sendHighMatchAlertUseCase;
    private final RetryTemplate transientRetryTemplate;

    public HighMatchNotificationConsumer(
            SendHighMatchAlertUseCase sendHighMatchAlertUseCase,
            AlertProperties alertProperties
    ) {
        this.sendHighMatchAlertUseCase = sendHighMatchAlertUseCase;
        this.transientRetryTemplate = buildTransientRetryTemplate(alertProperties.consumer().retry());
    }

    @RabbitListener(
            queues = RabbitMqTopology.QUEUE_JOBS_MATCHED,
            containerFactory = "rabbitListenerContainerFactory",
            autoStartup = "${careerradar.alerts.consumer.enabled:true}"
    )
    public void onHighMatchFound(HighMatchFoundMessage payload, Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String previousCorrelationId = MDC.get(MDC_CORRELATION_ID_KEY);
        String correlationId = resolveCorrelationId(payload, message);

        MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
        try {
            if (payload == null
                    || payload.matchEvaluationId() == null
                    || payload.jobPostingId() == null
                    || payload.candidateProfileId() == null) {
                log.error("Received invalid HighMatchFoundMessage missing required IDs; rejecting to DLQ [deliveryTag={}]",
                        deliveryTag);
                channel.basicNack(deliveryTag, false, false);
                return;
            }

            log.info("Consuming HighMatchFoundMessage for evaluation {} (job={}, market={}, score={})",
                    payload.matchEvaluationId(), payload.jobPostingId(), payload.market(), payload.totalScore());

            boolean sent = Boolean.TRUE.equals(transientRetryTemplate.execute(context -> {
                if (context.getRetryCount() > 0) {
                    log.warn("Retrying alert delivery for evaluation {} (attempt #{})",
                            payload.matchEvaluationId(), context.getRetryCount() + 1);
                }
                return sendHighMatchAlertUseCase.execute(
                        payload.matchEvaluationId(),
                        payload.jobPostingId(),
                        payload.candidateProfileId()
                );
            }));

            channel.basicAck(deliveryTag, false);
            log.info("Acknowledged HighMatchFoundMessage for evaluation {} (alertDelivered={})",
                    payload.matchEvaluationId(), sent);
        } catch (DomainException | IllegalArgumentException | IllegalStateException ex) {
            log.error("Irrecoverable error processing HighMatchFoundMessage {}; routing directly to DLQ: {}",
                    payload != null ? payload.matchEvaluationId() : "null", ex.getMessage());
            channel.basicNack(deliveryTag, false, false);
        } catch (RuntimeException ex) {
            log.error("Failed delivering alert for evaluation {} after retries; routing to DLQ: {}",
                    payload != null ? payload.matchEvaluationId() : "null", ex.getMessage(), ex);
            channel.basicNack(deliveryTag, false, false);
        } finally {
            CorrelationIdContext.restore(previousCorrelationId);
        }
    }

    private static String resolveCorrelationId(HighMatchFoundMessage payload, Message message) {
        if (payload != null && payload.correlationId() != null && !payload.correlationId().isBlank()) {
            return payload.correlationId().trim();
        }
        if (message != null && message.getMessageProperties() != null) {
            String amqpCorrelation = message.getMessageProperties().getCorrelationId();
            if (amqpCorrelation != null && !amqpCorrelation.isBlank()) {
                return amqpCorrelation.trim();
            }
            Object headerValue = message.getMessageProperties().getHeader(CORRELATION_HEADER);
            if (headerValue != null && !headerValue.toString().isBlank()) {
                return headerValue.toString().trim();
            }
        }
        return UUID.randomUUID().toString();
    }

    private static RetryTemplate buildTransientRetryTemplate(AlertProperties.Retry retryConfig) {
        Map<Class<? extends Throwable>, Boolean> retryableExceptions = new HashMap<>();
        retryableExceptions.put(AlertDeliveryException.class, true);
        retryableExceptions.put(ResourceAccessException.class, true);
        retryableExceptions.put(TransientDataAccessException.class, true);

        SimpleRetryPolicy retryPolicy = new SimpleRetryPolicy(
                Math.max(1, retryConfig.maxAttempts()),
                retryableExceptions,
                true,
                false
        );

        ExponentialBackOffPolicy backOffPolicy = new ExponentialBackOffPolicy();
        backOffPolicy.setInitialInterval(Math.max(1L, retryConfig.initialIntervalMs()));
        backOffPolicy.setMultiplier(Math.max(1.0, retryConfig.multiplier()));
        backOffPolicy.setMaxInterval(Math.max(retryConfig.initialIntervalMs(), retryConfig.maxIntervalMs()));

        RetryTemplate template = new RetryTemplate();
        template.setRetryPolicy(retryPolicy);
        template.setBackOffPolicy(backOffPolicy);
        return template;
    }
}
