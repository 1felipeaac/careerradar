package com.careerradar.infrastructure.observability;

import jakarta.servlet.FilterChain;
import org.aopalliance.intercept.MethodInvocation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CorrelationIdObservabilityTest {

    private final CorrelationIdHttpFilter httpFilter = new CorrelationIdHttpFilter();
    private final CorrelationIdRabbitMessagePostProcessor rabbitPostProcessor = new CorrelationIdRabbitMessagePostProcessor();
    private final CorrelationIdRabbitInterceptor rabbitInterceptor = new CorrelationIdRabbitInterceptor();

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void shouldPreserveSanitizedCorrelationIdFromHttpHeaderAndCleanupMdc() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/jobs");
        request.addHeader(CorrelationIdContext.HEADER_NAME, "corr-http-123\r\n");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<String> observedMdc = new AtomicReference<>();
        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(CorrelationIdContext.MDC_KEY));

        httpFilter.doFilter(request, response, chain);

        assertThat(observedMdc.get()).isEqualTo("corr-http-123");
        assertThat(response.getHeader(CorrelationIdContext.HEADER_NAME)).isEqualTo("corr-http-123");
        assertThat(MDC.get(CorrelationIdContext.MDC_KEY)).isNull();
    }

    @Test
    void shouldGenerateCorrelationIdWhenHttpHeaderIsMissing() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();

        AtomicReference<String> observedMdc = new AtomicReference<>();
        FilterChain chain = (req, res) -> observedMdc.set(MDC.get(CorrelationIdContext.MDC_KEY));

        httpFilter.doFilter(request, response, chain);

        assertThat(observedMdc.get()).isNotBlank();
        assertThat(response.getHeader(CorrelationIdContext.HEADER_NAME)).isEqualTo(observedMdc.get());
        assertThat(MDC.get(CorrelationIdContext.MDC_KEY)).isNull();
    }

    @Test
    void shouldAttachMdcCorrelationIdToOutboundRabbitMessages() {
        MDC.put(CorrelationIdContext.MDC_KEY, "corr-outbound-777");
        Message message = new Message(new byte[0], new MessageProperties());

        Message processed = rabbitPostProcessor.postProcessMessage(message);

        assertThat(processed.getMessageProperties().getCorrelationId()).isEqualTo("corr-outbound-777");
        assertThat(processed.getMessageProperties().getHeader(CorrelationIdContext.HEADER_NAME).toString())
                .isEqualTo("corr-outbound-777");
    }

    @Test
    void shouldPropagateCorrelationIdInInboundRabbitInterceptorAndCleanupAfterError() throws Throwable {
        MessageProperties props = new MessageProperties();
        props.setHeader(CorrelationIdContext.HEADER_NAME, "corr-amqp-999");
        Message incoming = new Message(new byte[0], props);

        MethodInvocation invocation = mock(MethodInvocation.class);
        when(invocation.getArguments()).thenReturn(new Object[]{null, incoming});

        AtomicReference<String> observedMdc = new AtomicReference<>();
        when(invocation.proceed()).thenAnswer(inv -> {
            observedMdc.set(MDC.get(CorrelationIdContext.MDC_KEY));
            throw new IllegalStateException("Simulated listener failure");
        });

        assertThatThrownBy(() -> rabbitInterceptor.invoke(invocation))
                .isInstanceOf(IllegalStateException.class);

        assertThat(observedMdc.get()).isEqualTo("corr-amqp-999");
        assertThat(MDC.get(CorrelationIdContext.MDC_KEY)).isNull();
    }
}
