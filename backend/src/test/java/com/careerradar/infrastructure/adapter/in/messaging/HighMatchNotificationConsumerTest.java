package com.careerradar.infrastructure.adapter.in.messaging;

import com.careerradar.application.usecase.SendHighMatchAlertUseCase;
import com.careerradar.domain.exception.EntityNotFoundException;
import com.careerradar.infrastructure.adapter.out.alert.AlertDeliveryException;
import com.careerradar.infrastructure.adapter.out.messaging.HighMatchFoundMessage;
import com.careerradar.infrastructure.config.AlertProperties;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HighMatchNotificationConsumerTest {

    @Mock
    private SendHighMatchAlertUseCase sendHighMatchAlertUseCase;

    @Mock
    private Channel channel;

    private HighMatchNotificationConsumer consumer;

    @BeforeEach
    void setUp() {
        AlertProperties properties = new AlertProperties(
                AlertProperties.AlertProvider.EMAIL,
                new AlertProperties.Consumer(true, new AlertProperties.Retry(3, 10, 1.5, 50)),
                new AlertProperties.Email("", 587, "", "", true, true, "no-reply@careerradar.local", "", "[CareerRadar]", Duration.ofSeconds(5), Duration.ofSeconds(10)),
                new AlertProperties.WhatsApp("https://graph.facebook.com", "v21.0", "", "", "", "", "pt_BR", Duration.ofSeconds(5), Duration.ofSeconds(10)),
                new AlertProperties.Telegram("https://api.telegram.org", "", "", Duration.ofSeconds(5), Duration.ofSeconds(10))
        );
        consumer = new HighMatchNotificationConsumer(sendHighMatchAlertUseCase, properties);
    }

    @Test
    void shouldPropagateCorrelationIdInMdcAndAckOnSuccess() throws Exception {
        UUID evalId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        HighMatchFoundMessage payload = new HighMatchFoundMessage(
                evalId, jobId, profileId, "INTERNATIONAL", 88, Instant.now(), "corr-alert-123"
        );
        Message message = buildMessage(11L);

        AtomicReference<String> observedMdc = new AtomicReference<>();
        when(sendHighMatchAlertUseCase.execute(evalId, jobId, profileId)).thenAnswer(inv -> {
            observedMdc.set(MDC.get(HighMatchNotificationConsumer.MDC_CORRELATION_ID_KEY));
            return true;
        });

        consumer.onHighMatchFound(payload, message, channel);

        assertThat(observedMdc.get()).isEqualTo("corr-alert-123");
        assertThat(MDC.get(HighMatchNotificationConsumer.MDC_CORRELATION_ID_KEY)).isNull();
        verify(channel).basicAck(11L, false);
    }

    @Test
    void shouldRetryTransientAlertDeliveryErrorsAndAckWhenRecovered() throws Exception {
        UUID evalId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        HighMatchFoundMessage payload = new HighMatchFoundMessage(
                evalId, jobId, profileId, "NATIONAL_BR", 82, Instant.now(), "corr-retry"
        );
        Message message = buildMessage(22L);

        when(sendHighMatchAlertUseCase.execute(evalId, jobId, profileId))
                .thenThrow(new AlertDeliveryException("Telegram 503"))
                .thenReturn(true);

        consumer.onHighMatchFound(payload, message, channel);

        verify(sendHighMatchAlertUseCase, times(2)).execute(evalId, jobId, profileId);
        verify(channel).basicAck(22L, false);
    }

    @Test
    void shouldRouteIrrecoverableDomainErrorsDirectlyToDlqWithoutRetry() throws Exception {
        UUID evalId = UUID.randomUUID();
        UUID jobId = UUID.randomUUID();
        UUID profileId = UUID.randomUUID();
        HighMatchFoundMessage payload = new HighMatchFoundMessage(
                evalId, jobId, profileId, "NATIONAL_BR", 82, Instant.now(), "corr-dlq"
        );
        Message message = buildMessage(33L);

        when(sendHighMatchAlertUseCase.execute(any(), any(), any()))
                .thenThrow(new EntityNotFoundException("MatchEvaluation", evalId));

        consumer.onHighMatchFound(payload, message, channel);

        verify(sendHighMatchAlertUseCase, times(1)).execute(evalId, jobId, profileId);
        verify(channel).basicNack(33L, false, false);
    }

    private static Message buildMessage(long deliveryTag) {
        MessageProperties props = new MessageProperties();
        props.setDeliveryTag(deliveryTag);
        return new Message(new byte[0], props);
    }
}
