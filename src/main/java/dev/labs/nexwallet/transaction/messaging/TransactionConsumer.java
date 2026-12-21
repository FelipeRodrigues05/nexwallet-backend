package dev.labs.nexwallet.transaction.messaging;

import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.exception.ComplianceBlockedException;
import dev.labs.nexwallet.common.exception.TransactionNotFoundException;
import dev.labs.nexwallet.transaction.enums.TransactionStatusEnum;
import dev.labs.nexwallet.transaction.model.Transaction;
import dev.labs.nexwallet.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.IdempotentConsumer;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "transaction-worker")
@RequiredArgsConstructor
public class TransactionConsumer {

    static final String CONSUMER = "transaction-worker";

    private static final Logger log = LoggerFactory.getLogger(TransactionConsumer.class);

    private final TransactionRepository transactionRepository;
    private final AccountFundsService accountFundsService;
    private final TransactionPublisher transactionPublisher;
    private final IdempotentConsumer idempotentConsumer;
    private final NexWalletMetrics metrics;

    @RabbitListener(queues = RabbitMQConfig.TRANSACTION_QUEUE)
    @Transactional
    public void consume(EventEnvelope event) {
        idempotentConsumer.handle(CONSUMER, event, EventTypes.TRANSACTION_REQUESTED,
                () -> process(event.requiredLong("transactionId")));
    }

    private void process(Long transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new TransactionNotFoundException(
                        String.format("Transaction with ID %s not found", transactionId)));

        Long accountId = transaction.getAccount().getId();

        try {
            switch (transaction.getType()) {
                case CREDIT, DEPOSIT -> accountFundsService.addFunds(accountId, transaction.getAmount());
                case DEBIT, WITHDRAW, FEE -> accountFundsService.subtractFunds(accountId, transaction.getAmount());
            }
            transactionPublisher.publishResponse(transactionId);
            metrics.transactionProcessed(transaction.getType().name(), "completed");
            log.debug("Transaction processed: id={} type={}", transactionId, transaction.getType());
        } catch (ComplianceBlockedException blocked) {
            // A business outcome, not a failure to retry: the transaction ends FAILED and the
            // compliance-engine keeps the case (and the reasons) for the analysts.
            transaction.setStatus(TransactionStatusEnum.FAILED);
            transactionRepository.save(transaction);
            metrics.transactionProcessed(transaction.getType().name(), "blocked");
            log.warn("Transaction blocked by compliance: id={} screeningId={} score={} decision={}", transactionId,
                    blocked.getDecision().screeningId(), blocked.getDecision().score(), blocked.getDecision().decision());
        } catch (Exception error) {
            metrics.transactionProcessed(transaction.getType().name(), "error");
            log.error("Failed to process transaction id={}: {}", transactionId, error.getMessage(), error);
            throw error;
        }
    }
}
