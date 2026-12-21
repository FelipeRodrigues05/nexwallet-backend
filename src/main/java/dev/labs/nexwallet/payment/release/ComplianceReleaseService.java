package dev.labs.nexwallet.payment.release;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.account.screening.PreApprovalContext;
import dev.labs.nexwallet.common.exception.ComplianceUnavailableException;
import dev.labs.nexwallet.common.exception.ErrorResponseDTO;
import dev.labs.nexwallet.common.observability.CorrelationId;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequest;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequestStatus;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequestStore;
import dev.labs.nexwallet.payment.operation.OperationResult;
import dev.labs.nexwallet.payment.operation.ReleasableOperation;
import dev.labs.nexwallet.payment.operation.ReleasableOperations;
import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.messaging.TransferPublisher;
import dev.labs.nexwallet.transfer.model.Transfer;
import dev.labs.nexwallet.transfer.repository.TransferRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Acts on an analyst's decision ({@code compliance.review-decided}) for movements the bank kept:
 *
 * <ul>
 *   <li>Requests held by {@code PaymentRequestExecutor}: approved ones are executed from their
 *       stored payload with the case as pre-approval ({@link PreApprovalContext}); rejected ones
 *       are closed as REJECTED.</li>
 *   <li>Queued transfers the transfer-worker held: approved ones go back to PENDING and are
 *       queued again; rejected ones end FAILED.</li>
 * </ul>
 *
 * <p>Each held request runs in a transaction of its own, so a release that fails (the balance
 * no longer covers it, the pre-approval expired) is recorded as FAILED without undoing the
 * caller's work. Only a HELD row is released, under a row lock, so a redelivered decision does
 * nothing. If the compliance-engine is unavailable the exception propagates and the decision
 * is redelivered; the request stays HELD.
 */
@Service
public class ComplianceReleaseService {

    private static final Logger log = LoggerFactory.getLogger(ComplianceReleaseService.class);

    private final IdempotentRequestStore store;
    private final ReleasableOperations operations;
    private final TransferRepository transferRepository;
    private final TransferPublisher transferPublisher;
    private final ObjectMapper objectMapper;
    private final NexWalletMetrics metrics;
    private final TransactionTemplate newTransaction;
    private final Clock clock;

    // Two constructors (the other takes a test clock): Spring must be told which one to use.
    @Autowired
    public ComplianceReleaseService(IdempotentRequestStore store, ReleasableOperations operations,
                                    TransferRepository transferRepository, TransferPublisher transferPublisher,
                                    ObjectMapper objectMapper, NexWalletMetrics metrics,
                                    PlatformTransactionManager transactionManager) {
        this(store, operations, transferRepository, transferPublisher, objectMapper, metrics, transactionManager,
                Clock.systemUTC());
    }

    ComplianceReleaseService(IdempotentRequestStore store, ReleasableOperations operations,
                             TransferRepository transferRepository, TransferPublisher transferPublisher,
                             ObjectMapper objectMapper, NexWalletMetrics metrics,
                             PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.operations = operations;
        this.transferRepository = transferRepository;
        this.transferPublisher = transferPublisher;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /** Call inside the consumer's transaction: transfer changes join it. */
    public void onReviewDecided(UUID screeningId, String decision, Instant preApprovalExpiresAt) {
        if (screeningId == null) return;
        boolean approved = "APPROVED".equals(decision);
        releaseTransfers(screeningId, approved);
        for (Long id : store.findHeldIds(screeningId)) {
            if (approved) release(id, screeningId, preApprovalExpiresAt);
            else reject(id);
        }
    }

    private void releaseTransfers(UUID screeningId, boolean approved) {
        for (Transfer transfer : transferRepository.findByScreeningIdAndStatus(screeningId, TransferStatusEnum.HELD_FOR_REVIEW)) {
            if (approved) {
                transfer.setStatus(TransferStatusEnum.PENDING);
                transferPublisher.publish(transfer.getId());
                log.info("Held transfer approved, queued again: id={} screeningId={}", transfer.getId(), screeningId);
            } else {
                transfer.setStatus(TransferStatusEnum.FAILED);
                log.info("Held transfer rejected by the analyst: id={} screeningId={}", transfer.getId(), screeningId);
            }
            transferRepository.save(transfer);
        }
    }

    private void release(long id, UUID screeningId, Instant expiresAt) {
        if (expiresAt != null && expiresAt.isBefore(clock.instant())) {
            fail(id, "The analyst's approval expired before it could be applied");
            return;
        }
        String operationName = null;
        String previousCorrelation = MDC.get(CorrelationId.MDC_KEY);
        try {
            operationName = newTransaction.execute(status -> {
                IdempotentRequest request = store.lockHeld(id).orElse(null);
                if (request == null) return null; // released or closed by another delivery
                if (request.correlationId() != null) MDC.put(CorrelationId.MDC_KEY, request.correlationId());
                OperationResult result = PreApprovalContext.with(screeningId, () -> execute(request));
                store.complete(id, IdempotentRequestStatus.HELD, result.httpStatus(), toJson(result.body()));
                log.info("Held payment released: operation={} key={} screeningId={}",
                        request.operation(), request.idempotencyKey(), screeningId);
                return request.operation();
            });
            if (operationName != null) metrics.paymentRequest(operationName, "released");
        } catch (ComplianceUnavailableException e) {
            throw e; // the decision is redelivered and the release retried
        } catch (RuntimeException e) {
            log.warn("Approved payment could not be executed: requestId={} screeningId={}: {}", id, screeningId, e.getMessage());
            fail(id, e.getMessage());
        } finally {
            if (previousCorrelation == null) MDC.remove(CorrelationId.MDC_KEY);
            else MDC.put(CorrelationId.MDC_KEY, previousCorrelation);
        }
    }

    private <P> OperationResult execute(IdempotentRequest request) {
        ReleasableOperation<P> operation = operations.get(request.operation());
        try {
            return operation.execute(objectMapper.readValue(request.requestPayload(), operation.payloadType()));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored payload of request " + request.id() + " is unreadable", e);
        }
    }

    private void reject(long id) {
        newTransaction.executeWithoutResult(status -> store.lockHeld(id).ifPresent(request -> {
            store.close(id, IdempotentRequestStatus.HELD, IdempotentRequestStatus.REJECTED, 403,
                    toJson(error(HttpStatus.FORBIDDEN, "Rejected by a compliance analyst")), "Rejected by a compliance analyst");
            metrics.paymentRequest(request.operation(), "release_rejected");
            log.info("Held payment rejected by the analyst: operation={} key={}", request.operation(), request.idempotencyKey());
        }));
    }

    private void fail(long id, String reason) {
        newTransaction.executeWithoutResult(status -> store.lockHeld(id).ifPresent(request -> {
            String message = "Approved by compliance, but could not be executed: " + reason;
            store.close(id, IdempotentRequestStatus.HELD, IdempotentRequestStatus.FAILED, 422,
                    toJson(error(HttpStatus.UNPROCESSABLE_ENTITY, message)), reason);
            metrics.paymentRequest(request.operation(), "release_failed");
        }));
    }

    private static ErrorResponseDTO error(HttpStatus status, String message) {
        return ErrorResponseDTO.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .build();
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
