package com.careerradar.infrastructure.adapter.out.messaging;

import com.careerradar.domain.model.event.HighMatchFoundEvent;
import com.careerradar.domain.model.event.JobIngestedEvent;
import com.careerradar.domain.port.out.JobEventPublisher;
import com.careerradar.infrastructure.config.RabbitMqTopology;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class RabbitMqJobEventPublisher implements JobEventPublisher {

    private final RabbitTemplate rabbitTemplate;

    public RabbitMqJobEventPublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    @Override
    public void publishJobIngested(JobIngestedEvent event) {
        JobIngestedMessage payload = JobIngestedMessage.from(event);
        rabbitTemplate.convertAndSend(
                RabbitMqTopology.EXCHANGE_EVENTS,
                RabbitMqTopology.ROUTING_KEY_JOB_INGESTED,
                payload,
                withCorrelationHeaders(event.correlationId())
        );
    }

    @Override
    public void publishHighMatchFound(HighMatchFoundEvent event) {
        HighMatchFoundMessage payload = HighMatchFoundMessage.from(event);
        rabbitTemplate.convertAndSend(
                RabbitMqTopology.EXCHANGE_EVENTS,
                RabbitMqTopology.ROUTING_KEY_JOB_MATCHED,
                payload,
                withCorrelationHeaders(event.correlationId())
        );
    }

    private MessagePostProcessor withCorrelationHeaders(String correlationId) {
        return message -> {
            message.getMessageProperties().setMessageId(UUID.randomUUID().toString());
            if (correlationId != null && !correlationId.isBlank()) {
                message.getMessageProperties().setCorrelationId(correlationId);
                message.getMessageProperties().setHeader("X-Correlation-Id", correlationId);
            }
            return message;
        };
    }
}
