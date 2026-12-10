package dev.labs.nexwallet.transaction.messaging;

import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.transaction.service.CompleteTransactionService;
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
public class TransactionResponseConsumer {

    static final String CONSUMER = "transaction-completion";

    private static final Logger log = LoggerFactory.getLogger(TransactionResponseConsumer.class);

    private final CompleteTransactionService completeTransactionService;
    private final IdempotentConsumer idempotentConsumer;

    @RabbitListener(queues = RabbitMQConfig.TRANSACTION_RESPONSE_QUEUE)
    @Transactional
    public void consume(EventEnvelope event) {
        idempotentConsumer.handle(CONSUMER, event, EventTypes.TRANSACTION_COMPLETED,
                () -> complete(event.requiredLong("transactionId")));
    }

    private void complete(Long transactionId) {
        try {
            completeTransactionService.complete(transactionId);
        } catch (Exception error) {
            log.error("Failed to complete transaction id={}: {}", transactionId, error.getMessage(), error);
            throw error;
        }
    }
}
