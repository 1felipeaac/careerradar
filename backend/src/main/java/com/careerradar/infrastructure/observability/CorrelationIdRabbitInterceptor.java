package com.careerradar.infrastructure.observability;

import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.stereotype.Component;

import java.util.Collection;

/**
 * Inbound RabbitMQ listener advice (MethodInterceptor) that extracts correlationId from
 * incoming AMQP message properties/headers and propagates it to SLF4J MDC for the full listener lifecycle.
 */
@Component
public class CorrelationIdRabbitInterceptor implements MethodInterceptor {

    @Override
    public Object invoke(MethodInvocation invocation) throws Throwable {
        String previousCorrelationId = MDC.get(CorrelationIdContext.MDC_KEY);
        Message incomingMessage = extractMessage(invocation.getArguments());
        String correlationId = resolveFromMessage(incomingMessage);

        MDC.put(CorrelationIdContext.MDC_KEY, correlationId);
        try {
            return invocation.proceed();
        } finally {
            CorrelationIdContext.restore(previousCorrelationId);
        }
    }

    private static Message extractMessage(Object[] args) {
        if (args == null) {
            return null;
        }
        for (Object arg : args) {
            if (arg instanceof Message message) {
                return message;
            }
            if (arg instanceof Collection<?> collection) {
                for (Object item : collection) {
                    if (item instanceof Message message) {
                        return message;
                    }
                }
            }
        }
        return null;
    }

    private static String resolveFromMessage(Message message) {
        if (message == null || message.getMessageProperties() == null) {
            return CorrelationIdContext.currentOrGenerate();
        }
        MessageProperties props = message.getMessageProperties();
        Object headerVal = props.getHeader(CorrelationIdContext.HEADER_NAME);
        return CorrelationIdContext.resolveOrGenerate(
                props.getCorrelationId(),
                headerVal != null ? headerVal.toString() : null,
                MDC.get(CorrelationIdContext.MDC_KEY)
        );
    }
}
