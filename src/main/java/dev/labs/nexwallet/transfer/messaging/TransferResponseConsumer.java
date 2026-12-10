package dev.labs.nexwallet.transfer.messaging;

import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.transfer.service.CompleteTransferService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.IdempotentConsumer;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "api", matchIfMissing = true)
@RequiredArgsConstructor
public class TransferResponseConsumer {

    static final String CONSUMER = "transfer-completion";

    private static final Logger log = LoggerFactory.getLogger(TransferResponseConsumer.class);

    private final CompleteTransferService completeTransferService;
    private final IdempotentConsumer idempotentConsumer;

    @RabbitListener(queues = RabbitMQConfig.TRANSFER_RESPONSE_QUEUE)
    @Transactional
    public void consume(EventEnvelope event) {
        idempotentConsumer.handle(CONSUMER, event, EventTypes.TRANSFER_COMPLETED,
                () -> complete(event.requiredLong("transferId")));
    }

    private void complete(Long transferId) {
        try {
            completeTransferService.complete(transferId);
        } catch (Exception error) {
            log.error("Failed to complete transfer id={}: {}", transferId, error.getMessage(), error);
            throw error;
        }
    }
}
