package dev.labs.nexwallet.common.config.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableRabbit
public class RabbitMQConfig {

    public static final String TRANSACTION_EXCHANGE = "transaction.exchange";
    public static final String TRANSACTION_QUEUE = "transaction.queue";
    public static final String TRANSACTION_RESPONSE_QUEUE = "transaction.response.queue";
    public static final String TRANSACTION_DLQ = "transaction.dlq";

    public static final String TRANSFER_EXCHANGE = "transfer.exchange";
    public static final String TRANSFER_QUEUE = "transfer.queue";
    public static final String TRANSFER_RESPONSE_QUEUE = "transfer.response.queue";
    public static final String TRANSFER_DLQ = "transfer.dlq";

    public static final String ROUTING_KEY_PROCESS = "process";
    public static final String ROUTING_KEY_RESPONSE = "response";

    /**
     * Domain events between services (topic exchange, routing key = event type). Each
     * consumer declares and binds its own queue; the compliance-engine declares its own.
     */
    public static final String EVENTS_EXCHANGE = "nexwallet.events";
    /** Compliance-engine events the bank records in its audit log. */
    public static final String COMPLIANCE_EVENTS_QUEUE = "bank.compliance-events";
    public static final String COMPLIANCE_EVENTS_DLQ = "bank.compliance-events.dlq";
    /** The compliance-engine's screening queue (request/reply, declared by the engine). */
    public static final String COMPLIANCE_SCREENING_QUEUE = "compliance.screening";

    @Bean
    public DirectExchange transactionExchange() {
        return new DirectExchange(TRANSACTION_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange transferExchange() {
        return new DirectExchange(TRANSFER_EXCHANGE, true, false);
    }

    @Bean
    public Queue transactionQueue() {
        return QueueBuilder.durable(TRANSACTION_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", TRANSACTION_DLQ)
                .build();
    }

    @Bean
    public Queue transactionResponseQueue() {
        return QueueBuilder.durable(TRANSACTION_RESPONSE_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", TRANSACTION_DLQ)
                .build();
    }

    @Bean
    public Queue transactionDlq() {
        return QueueBuilder.durable(TRANSACTION_DLQ).build();
    }

    @Bean
    public Queue transferQueue() {
        return QueueBuilder.durable(TRANSFER_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", TRANSFER_DLQ)
                .build();
    }

    @Bean
    public Queue transferResponseQueue() {
        return QueueBuilder.durable(TRANSFER_RESPONSE_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", TRANSFER_DLQ)
                .build();
    }

    @Bean
    public Queue transferDlq() {
        return QueueBuilder.durable(TRANSFER_DLQ).build();
    }

    @Bean
    public Binding transactionQueueBinding(Queue transactionQueue, DirectExchange transactionExchange) {
        return BindingBuilder.bind(transactionQueue).to(transactionExchange).with(ROUTING_KEY_PROCESS);
    }

    @Bean
    public Binding transactionResponseQueueBinding(Queue transactionResponseQueue, DirectExchange transactionExchange) {
        return BindingBuilder.bind(transactionResponseQueue).to(transactionExchange).with(ROUTING_KEY_RESPONSE);
    }

    @Bean
    public Binding transferQueueBinding(Queue transferQueue, DirectExchange transferExchange) {
        return BindingBuilder.bind(transferQueue).to(transferExchange).with(ROUTING_KEY_PROCESS);
    }

    @Bean
    public Binding transferResponseQueueBinding(Queue transferResponseQueue, DirectExchange transferExchange) {
        return BindingBuilder.bind(transferResponseQueue).to(transferExchange).with(ROUTING_KEY_RESPONSE);
    }

    @Bean
    public TopicExchange eventsExchange() {
        return new TopicExchange(EVENTS_EXCHANGE, true, false);
    }

    @Bean
    public Queue complianceEventsQueue() {
        return QueueBuilder.durable(COMPLIANCE_EVENTS_QUEUE)
                .withArgument("x-dead-letter-exchange", "")
                .withArgument("x-dead-letter-routing-key", COMPLIANCE_EVENTS_DLQ)
                .build();
    }

    @Bean
    public Queue complianceEventsDlq() {
        return QueueBuilder.durable(COMPLIANCE_EVENTS_DLQ).build();
    }

    @Bean
    public Binding complianceEventsBinding(Queue complianceEventsQueue, TopicExchange eventsExchange) {
        return BindingBuilder.bind(complianceEventsQueue).to(eventsExchange).with("compliance.#");
    }

    @Bean
    public MessageConverter messageConverter(ObjectMapper objectMapper) {
        // Spring's ObjectMapper reads EventEnvelope.occurredAt (java.time). Listeners take
        // EventEnvelope and the type is inferred from the method parameter.
        return new Jackson2JsonMessageConverter(objectMapper);
    }
}
