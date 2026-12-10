package dev.labs.nexwallet.transaction.messaging;

import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.OutboxPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Transaction events go through the outbox: they are stored with the caller's database
 * transaction and sent to RabbitMQ only after it commits. Call inside a transaction.
 */
@Component
@RequiredArgsConstructor
public class TransactionPublisher {

    private final OutboxPublisher outboxPublisher;

    /** {@code transaction.requested}: asks the transaction-worker to process the transaction. */
    public void publish(Long transactionId) {
        outboxPublisher.enqueue(RabbitMQConfig.TRANSACTION_EXCHANGE, RabbitMQConfig.ROUTING_KEY_PROCESS,
                EventTypes.TRANSACTION_REQUESTED, Map.of("transactionId", transactionId));
    }

    /** {@code transaction.completed}: tells the api the transaction was processed. */
    public void publishResponse(Long transactionId) {
        outboxPublisher.enqueue(RabbitMQConfig.TRANSACTION_EXCHANGE, RabbitMQConfig.ROUTING_KEY_RESPONSE,
                EventTypes.TRANSACTION_COMPLETED, Map.of("transactionId", transactionId));
    }
}
