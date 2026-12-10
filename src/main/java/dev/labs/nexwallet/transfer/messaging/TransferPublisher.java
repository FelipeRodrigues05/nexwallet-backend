package dev.labs.nexwallet.transfer.messaging;

import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.OutboxPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Transfer events go through the outbox: they are stored with the caller's database
 * transaction and sent to RabbitMQ only after it commits. Call inside a transaction.
 */
@Component
@RequiredArgsConstructor
public class TransferPublisher {

    private final OutboxPublisher outboxPublisher;

    /** {@code transfer.requested}: asks the transfer-worker to process the transfer. */
    public void publish(Long transferId) {
        outboxPublisher.enqueue(RabbitMQConfig.TRANSFER_EXCHANGE, RabbitMQConfig.ROUTING_KEY_PROCESS,
                EventTypes.TRANSFER_REQUESTED, Map.of("transferId", transferId));
    }

    /** {@code transfer.completed}: tells the api the transfer was processed. */
    public void publishResponse(Long transferId) {
        outboxPublisher.enqueue(RabbitMQConfig.TRANSFER_EXCHANGE, RabbitMQConfig.ROUTING_KEY_RESPONSE,
                EventTypes.TRANSFER_COMPLETED, Map.of("transferId", transferId));
    }
}
