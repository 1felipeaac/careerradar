package com.careerradar.infrastructure.config;

import com.careerradar.infrastructure.observability.CorrelationIdRabbitInterceptor;
import com.careerradar.infrastructure.observability.CorrelationIdRabbitMessagePostProcessor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.ExchangeBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMqConfig {

    @Bean
    public TopicExchange careerRadarEventsExchange() {
        return ExchangeBuilder
                .topicExchange(RabbitMqTopology.EXCHANGE_EVENTS)
                .durable(true)
                .build();
    }

    @Bean
    public DirectExchange careerRadarDeadLetterExchange() {
        return ExchangeBuilder
                .directExchange(RabbitMqTopology.EXCHANGE_DLX)
                .durable(true)
                .build();
    }

    @Bean
    public Queue jobsIngestedQueue() {
        return QueueBuilder
                .durable(RabbitMqTopology.QUEUE_JOBS_INGESTED)
                .deadLetterExchange(RabbitMqTopology.EXCHANGE_DLX)
                .deadLetterRoutingKey(RabbitMqTopology.ROUTING_KEY_JOB_INGESTED_DLQ)
                .build();
    }

    @Bean
    public Queue jobsIngestedDeadLetterQueue() {
        return QueueBuilder
                .durable(RabbitMqTopology.QUEUE_JOBS_INGESTED_DLQ)
                .build();
    }

    @Bean
    public Queue jobsMatchedQueue() {
        return QueueBuilder
                .durable(RabbitMqTopology.QUEUE_JOBS_MATCHED)
                .deadLetterExchange(RabbitMqTopology.EXCHANGE_DLX)
                .deadLetterRoutingKey(RabbitMqTopology.ROUTING_KEY_JOB_MATCHED_DLQ)
                .build();
    }

    @Bean
    public Queue jobsMatchedDeadLetterQueue() {
        return QueueBuilder
                .durable(RabbitMqTopology.QUEUE_JOBS_MATCHED_DLQ)
                .build();
    }

    @Bean
    public Binding jobsIngestedBinding(Queue jobsIngestedQueue, TopicExchange careerRadarEventsExchange) {
        return BindingBuilder
                .bind(jobsIngestedQueue)
                .to(careerRadarEventsExchange)
                .with(RabbitMqTopology.ROUTING_KEY_JOB_INGESTED);
    }

    @Bean
    public Binding jobsIngestedDeadLetterBinding(
            Queue jobsIngestedDeadLetterQueue,
            DirectExchange careerRadarDeadLetterExchange
    ) {
        return BindingBuilder
                .bind(jobsIngestedDeadLetterQueue)
                .to(careerRadarDeadLetterExchange)
                .with(RabbitMqTopology.ROUTING_KEY_JOB_INGESTED_DLQ);
    }

    @Bean
    public Binding jobsMatchedBinding(Queue jobsMatchedQueue, TopicExchange careerRadarEventsExchange) {
        return BindingBuilder
                .bind(jobsMatchedQueue)
                .to(careerRadarEventsExchange)
                .with(RabbitMqTopology.ROUTING_KEY_JOB_MATCHED);
    }

    @Bean
    public Binding jobsMatchedDeadLetterBinding(
            Queue jobsMatchedDeadLetterQueue,
            DirectExchange careerRadarDeadLetterExchange
    ) {
        return BindingBuilder
                .bind(jobsMatchedDeadLetterQueue)
                .to(careerRadarDeadLetterExchange)
                .with(RabbitMqTopology.ROUTING_KEY_JOB_MATCHED_DLQ);
    }

    @Bean
    public MessageConverter rabbitMessageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    @Bean
    public RabbitTemplate rabbitTemplate(
            ConnectionFactory connectionFactory,
            MessageConverter rabbitMessageConverter,
            CorrelationIdRabbitMessagePostProcessor correlationIdRabbitMessagePostProcessor
    ) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(rabbitMessageConverter);
        template.setBeforePublishPostProcessors(correlationIdRabbitMessagePostProcessor);
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory,
            MessageConverter rabbitMessageConverter,
            CorrelationIdRabbitInterceptor correlationIdRabbitInterceptor
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(rabbitMessageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setDefaultRequeueRejected(false);
        factory.setAdviceChain(correlationIdRabbitInterceptor);
        return factory;
    }
}
