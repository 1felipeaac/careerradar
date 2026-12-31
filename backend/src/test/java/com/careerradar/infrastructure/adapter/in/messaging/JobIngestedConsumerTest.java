package com.careerradar.infrastructure.adapter.in.messaging;

import com.careerradar.application.dto.EvaluationOutcome;
import com.careerradar.application.usecase.EvaluateJobMatchUseCase;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.domain.model.vo.JobStatus;
import com.careerradar.infrastructure.adapter.out.ai.AiTransientException;
import com.careerradar.infrastructure.adapter.out.messaging.JobIngestedMessage;
import com.careerradar.infrastructure.config.MatchingProperties;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JobIngestedConsumerTest {

    @Mock
    private EvaluateJobMatchUseCase evaluateJobMatchUseCase;

    @Mock
    private Channel channel;

    private JobIngestedConsumer consumer;

    @BeforeEach
    void setUp() {
        MatchingProperties properties = new MatchingProperties(
                new MatchingProperties.Prefilter(0.25, 1),
                75,
                new MatchingProperties.Consumer(true, new MatchingProperties.Retry(3, 5L, 1.5, 20L))
        );
        consumer = new JobIngestedConsumer(evaluateJobMatchUseCase, properties);
    }

    @Test
    void shouldPropagateCorrelationIdInMdcAndAckOnSuccess() throws Exception {
        UUID jobId = UUID.randomUUID();
        String expectedCorrelationId = "corr-mdc-123";
        AtomicReference<String> capturedMdc = new AtomicReference<>();

        when(evaluateJobMatchUseCase.execute(jobId, expectedCorrelationId)).thenAnswer(inv -> {
            capturedMdc.set(MDC.get(JobIngestedConsumer.MDC_CORRELATION_ID_KEY));
            return new EvaluationOutcome(jobId, JobStatus.EVALUATED, 1, 0, 1);
        });

        JobIngestedMessage payload = new JobIngestedMessage(
                jobId, "a".repeat(64), "NATIONAL_BR", "github-br", Instant.now(), expectedCorrelationId
        );
        Message amqpMessage = buildMessage(42L, expectedCorrelationId);

        consumer.onJobIngested(payload, amqpMessage, channel);

        assertThat(capturedMdc.get()).isEqualTo(expectedCorrelationId);
        assertThat(MDC.get(JobIngestedConsumer.MDC_CORRELATION_ID_KEY)).isNull();
        verify(channel).basicAck(42L, false);
    }

    @Test
    void shouldRetryTransientErrorsAndAckWhenRecoverySucceeds() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(evaluateJobMatchUseCase.execute(any(), anyString()))
                .thenThrow(new AiTransientException("Temporary 503"))
                .thenThrow(new AiTransientException("Temporary 429"))
                .thenReturn(new EvaluationOutcome(jobId, JobStatus.EVALUATED, 1, 0, 0));

        JobIngestedMessage payload = new JobIngestedMessage(
                jobId, "b".repeat(64), "INTERNATIONAL", "remotive", Instant.now(), "corr-retry"
        );
        Message amqpMessage = buildMessage(7L, "corr-retry");

        consumer.onJobIngested(payload, amqpMessage, channel);

        verify(evaluateJobMatchUseCase, times(3)).execute(jobId, "corr-retry");
        verify(channel).basicAck(7L, false);
    }

    @Test
    void shouldNackWithoutRequeueImmediatelyOnIrrecoverableError() throws Exception {
        UUID jobId = UUID.randomUUID();
        when(evaluateJobMatchUseCase.execute(any(), anyString()))
                .thenThrow(new EntityNotFoundException("JobPosting", jobId));

        JobIngestedMessage payload = new JobIngestedMessage(
                jobId, "c".repeat(64), "NATIONAL_BR", "github-br", Instant.now(), "corr-dlq"
        );
        Message amqpMessage = buildMessage(99L, "corr-dlq");

        consumer.onJobIngested(payload, amqpMessage, channel);

        verify(evaluateJobMatchUseCase, times(1)).execute(jobId, "corr-dlq");
        verify(channel).basicNack(99L, false, false);
        assertThat(MDC.get(JobIngestedConsumer.MDC_CORRELATION_ID_KEY)).isNull();
    }

    private Message buildMessage(long deliveryTag, String correlationId) {
        MessageProperties props = new MessageProperties();
        props.setDeliveryTag(deliveryTag);
        props.setCorrelationId(correlationId);
        return new Message(new byte[0], props);
    }
}
