package com.careerradar.infrastructure.adapter.in.messaging;

import com.careerradar.application.dto.EvaluationOutcome;
import com.careerradar.application.usecase.EvaluateJobMatchUseCase;
import com.careerradar.domain.exception.DomainException;
import com.careerradar.infrastructure.adapter.out.ai.AiNonRetryableException;
import com.careerradar.infrastructure.adapter.out.ai.AiTransientException;
import com.careerradar.infrastructure.adapter.out.messaging.JobIngestedMessage;
import com.careerradar.infrastructure.config.MatchingProperties;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import com.careerradar.infrastructure.observability.CorrelationIdContext;
import com.rabbitmq.client.Channel;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.ratelimiter.RequestNotPermitted;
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
 * RabbitMQ consumer for jobs.ingested.q with manual ACK, MDC correlationId propagation,
 * exponential-backoff retry for transient errors, and immediate DLQ routing for irrecoverable errors.
 */
@Component
public class JobIngestedConsumer {

    public static final String MDC_CORRELATION_ID_KEY = "correlationId";
    private static final String CORRELATION_HEADER = "X-Correlation-Id";

    private static final Logger log = LoggerFactory.getLogger(JobIngestedConsumer.class);

    private final EvaluateJobMatchUseCase evaluateJobMatchUseCase;
    private final RetryTemplate transientRetryTemplate;

    public JobIngestedConsumer(
            EvaluateJobMatchUseCase evaluateJobMatchUseCase,
            MatchingProperties matchingProperties
    ) {
        this.evaluateJobMatchUseCase = evaluateJobMatchUseCase;
        this.transientRetryTemplate = buildTransientRetryTemplate(matchingProperties.consumer().retry());
    }

    @RabbitListener(
            queues = RabbitMqTopology.QUEUE_JOBS_INGESTED,
            containerFactory = "rabbitListenerContainerFactory",
            autoStartup = "${careerradar.matching.consumer.enabled:true}"
    )
    public void onJobIngested(JobIngestedMessage payload, Message message, Channel channel) throws IOException {
        long deliveryTag = message.getMessageProperties().getDeliveryTag();
        String previousCorrelationId = MDC.get(MDC_CORRELATION_ID_KEY);
        String correlationId = resolveCorrelationId(payload, message);

        MDC.put(MDC_CORRELATION_ID_KEY, correlationId);
        try {
            if (payload == null || payload.jobPostingId() == null) {
                log.error("Received invalid JobIngestedMessage without jobPostingId; rejecting to DLQ [deliveryTag={}]",
                        deliveryTag);
                channel.basicNack(deliveryTag, false, false);
                return;
            }

            UUID jobPostingId = payload.jobPostingId();
            log.info("Consuming JobIngestedMessage for job {} (market={}, source={})",
                    jobPostingId, payload.market(), payload.source());

            EvaluationOutcome outcome = transientRetryTemplate.execute(context -> {
                if (context.getRetryCount() > 0) {
                    log.warn("Retrying evaluation for job {} (attempt #{})", jobPostingId, context.getRetryCount() + 1);
                }
                return evaluateJobMatchUseCase.execute(jobPostingId, correlationId);
            });

            channel.basicAck(deliveryTag, false);
            log.info("Acknowledged job {} -> finalStatus={}, evaluated={}, rejectedPrefilter={}, highMatches={}",
                    jobPostingId,
                    outcome.finalStatus(),
                    outcome.profilesEvaluated(),
                    outcome.profilesRejectedByPrefilter(),
                    outcome.highMatchesPublished());
        } catch (DomainException | AiNonRetryableException | IllegalArgumentException ex) {
            log.error("Irrecoverable error processing job {}; routing directly to DLQ: {}",
                    payload != null ? payload.jobPostingId() : "null", ex.getMessage());
            channel.basicNack(deliveryTag, false, false);
        } catch (RuntimeException ex) {
            log.error("Failed processing job {} after retries; routing to DLQ: {}",
                    payload != null ? payload.jobPostingId() : "null", ex.getMessage(), ex);
            channel.basicNack(deliveryTag, false, false);
        } finally {
            CorrelationIdContext.restore(previousCorrelationId);
        }
    }

    private static String resolveCorrelationId(JobIngestedMessage payload, Message message) {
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

    private static RetryTemplate buildTransientRetryTemplate(MatchingProperties.Retry retryConfig) {
        Map<Class<? extends Throwable>, Boolean> retryableExceptions = new HashMap<>();
        retryableExceptions.put(AiTransientException.class, true);
        retryableExceptions.put(CallNotPermittedException.class, true);
        retryableExceptions.put(RequestNotPermitted.class, true);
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
