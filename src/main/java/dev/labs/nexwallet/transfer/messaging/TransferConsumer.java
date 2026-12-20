package dev.labs.nexwallet.transfer.messaging;

import dev.labs.nexwallet.account.screening.PreApprovalContext;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.exception.ComplianceBlockedException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.common.exception.TransferNotFoundException;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.IdempotentConsumer;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Executes a queued transfer: debit and credit in one {@link AccountFundsService#transferFunds}
 * call, so they are screened once by the compliance-engine and commit or fail together.
 *
 * <p>The two legs are then recorded as COMPLETED transactions for the statement; they are not
 * queued to the transaction-worker, which would move the money a second time.
 *
 * <p>A compliance rejection or a balance that no longer covers the amount is a business outcome:
 * the transfer ends FAILED and the message is acknowledged. A REVIEW decision parks it as
 * HELD_FOR_REVIEW with the case id; {@code ComplianceReleaseService} queues it again once the
 * analyst approves, and this run then presents the case as pre-approval. Anything else is
 * rethrown and retried.
 */
@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "transfer-worker")
@RequiredArgsConstructor
public class TransferConsumer {

    static final String CONSUMER = "transfer-worker";

    private static final Logger log = LoggerFactory.getLogger(TransferConsumer.class);

    private final TransferRepository transferRepository;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final TransferPublisher transferPublisher;
    private final IdempotentConsumer idempotentConsumer;
    private final NexWalletMetrics metrics;

    @RabbitListener(queues = RabbitMQConfig.TRANSFER_QUEUE)
    @Transactional
    public void consume(EventEnvelope event) {
        idempotentConsumer.handle(CONSUMER, event, EventTypes.TRANSFER_REQUESTED,
                () -> process(event.requiredLong("transferId")));
    }

    private void process(Long transferId) {
        Transfer transfer = transferRepository.findById(transferId)
                .orElseThrow(() -> new TransferNotFoundException(
                        String.format("Transfer with ID %s not found", transferId)));

        if (transfer.getStatus() != TransferStatusEnum.PENDING) {
            log.warn("Transfer already {}: id={}, skipping", transfer.getStatus(), transferId);
            return;
        }

        Long fromId = transfer.getFromAccount().getId();
        Long toId = transfer.getToAccount().getId();
        try {
            // After an approved review, screeningId names the case whose approval to consume.
            PreApprovalContext.with(transfer.getScreeningId(), () -> {
                accountFundsService.transferFunds(fromId, toId, transfer.getAmount());
                return null;
            });
        } catch (MovementUnderReviewException held) {
            transfer.setStatus(TransferStatusEnum.HELD_FOR_REVIEW);
            transfer.setScreeningId(held.getDecision().screeningId());
            transferRepository.save(transfer);
            metrics.transferProcessed("held");
            log.info("Transfer held for compliance review: id={} screeningId={} score={}", transferId,
                    held.getDecision().screeningId(), held.getDecision().score());
            return;
        } catch (ComplianceBlockedException blocked) {
            fail(transfer);
            metrics.transferProcessed("blocked");
            log.warn("Transfer blocked by compliance: id={} screeningId={} score={} decision={}", transferId,
                    blocked.getDecision().screeningId(), blocked.getDecision().score(), blocked.getDecision().decision());
            return;
        } catch (InsufficientFundsException insufficient) {
            fail(transfer);
            metrics.transferProcessed("insufficient_funds");
            log.warn("Transfer failed, insufficient funds at execution: id={} from={} amount={}",
                    transferId, fromId, transfer.getAmount());
            return;
        } catch (RuntimeException error) {
            metrics.transferProcessed("error");
            log.error("Failed to process transfer id={}: {}", transferId, error.getMessage(), error);
            throw error;
        }

        createTransactionService.record(new CreateTransactionDTO(
                transfer.getFromAccount(), TransactionTypeEnum.DEBIT, transfer.getAmount(), transfer.getDescription()));
        createTransactionService.record(new CreateTransactionDTO(
                transfer.getToAccount(), TransactionTypeEnum.CREDIT, transfer.getAmount(), transfer.getDescription()));

        transferPublisher.publishResponse(transferId);
        metrics.transferProcessed("completed");
        log.info("Transfer processed: id={} from={} to={} amount={}", transferId, fromId, toId, transfer.getAmount());
    }

    private void fail(Transfer transfer) {
        transfer.setStatus(TransferStatusEnum.FAILED);
        transferRepository.save(transfer);
    }
}
