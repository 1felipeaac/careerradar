package com.careerradar.infrastructure.observability;

import org.slf4j.MDC;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.stereotype.Component;

/**
 * Outbound RabbitMQ MessagePostProcessor ensuring every published AMQP message carries
 * correlationId in both AMQP standard properties and the X-Correlation-Id header.
 */
@Component
public class CorrelationIdRabbitMessagePostProcessor implements MessagePostProcessor {

    @Override
    public Message postProcessMessage(Message message) throws AmqpException {
        MessageProperties props = message.getMessageProperties();
        if (props == null) {
            return message;
        }
        Object headerVal = props.getHeader(CorrelationIdContext.HEADER_NAME);
        String correlationId = CorrelationIdContext.resolveOrGenerate(
                props.getCorrelationId(),
                headerVal != null ? headerVal.toString() : null,
                MDC.get(CorrelationIdContext.MDC_KEY)
        );
        props.setCorrelationId(correlationId);
        props.setHeader(CorrelationIdContext.HEADER_NAME, correlationId);
        return message;
    }
}
