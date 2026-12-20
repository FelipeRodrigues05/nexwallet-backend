package dev.labs.nexwallet.payment.release;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;
import dev.labs.nexwallet.account.screening.PreApprovalContext;
import dev.labs.nexwallet.common.exception.ComplianceUnavailableException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ComplianceReleaseServiceTest {

    record Payload(Long account, String amount) {
    }

    private static final Instant NOW = Instant.parse("2026-12-20T12:00:00Z");
    private static final UUID CASE = UUID.randomUUID();

    @Mock private IdempotentRequestStore store;
    @Mock private TransferRepository transferRepository;
    @Mock private TransferPublisher transferPublisher;
    @Mock private NexWalletMetrics metrics;
    @Mock private PlatformTransactionManager transactionManager;

    private final AtomicReference<UUID> preApprovalSeen = new AtomicReference<>();
    private Function<Payload, OperationResult> behaviour = p -> OperationResult.ok(Map.of("paid", p.amount()));
    private ComplianceReleaseService service;

    @BeforeEach
    void setUp() {
        ReleasableOperation<Payload> operation = new ReleasableOperation<>() {
            public String name() { return "TEST_OP"; }
            public Class<Payload> payloadType() { return Payload.class; }
            public OperationResult execute(Payload payload) {
                preApprovalSeen.set(PreApprovalContext.current());
                return behaviour.apply(payload);
            }
        };
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new ComplianceReleaseService(store, new ReleasableOperations(List.of(operation)), transferRepository,
                transferPublisher, new ObjectMapper().registerModule(new JavaTimeModule()), metrics, transactionManager,
                Clock.fixed(NOW, ZoneOffset.UTC));
        when(store.findHeldIds(CASE)).thenReturn(List.of(7L));
        when(store.lockHeld(7L)).thenReturn(Optional.of(held()));
        when(transferRepository.findByScreeningIdAndStatus(any(), any())).thenReturn(List.of());
    }

    @Test
    void anApprovedRequestIsExecutedWithItsCaseAsPreApproval() {
        service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600));

        assertThat(preApprovalSeen.get()).isEqualTo(CASE);
        assertThat(PreApprovalContext.current()).isNull();
        verify(store).complete(eq(7L), eq(IdempotentRequestStatus.HELD), eq(200), eq("{\"paid\":\"10.00\"}"));
        verify(metrics).paymentRequest("TEST_OP", "released");
    }

    @Test
    void anApprovedRequestThatCanNoLongerRunIsRecordedAsFailed() {
        behaviour = p -> { throw new InsufficientFundsException("Insufficient funds in account"); };

        service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600));

        verify(store, never()).complete(anyLong(), any(), anyInt(), anyString());
        verify(store).close(eq(7L), eq(IdempotentRequestStatus.HELD), eq(IdempotentRequestStatus.FAILED), eq(422),
                contains("Insufficient funds"), eq("Insufficient funds in account"));
        verify(metrics).paymentRequest("TEST_OP", "release_failed");
    }

    @Test
    void aPreApprovalTheEngineNoLongerHasFailsTheRequest() {
        behaviour = p -> { throw new MovementUnderReviewException(new ScreeningDecision(UUID.randomUUID(), 60, "REVIEW", List.of())); };

        service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600));

        verify(store).close(eq(7L), eq(IdempotentRequestStatus.HELD), eq(IdempotentRequestStatus.FAILED), eq(422),
                anyString(), anyString());
    }

    @Test
    void anUnavailableEngineLeavesTheRequestHeldForTheRedelivery() {
        behaviour = p -> { throw new ComplianceUnavailableException("timed out", null); };

        assertThatThrownBy(() -> service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600)))
                .isInstanceOf(ComplianceUnavailableException.class);
        verify(store, never()).close(anyLong(), any(), any(), anyInt(), any(), any());
    }

    @Test
    void anExpiredApprovalIsNotAttempted() {
        service.onReviewDecided(CASE, "APPROVED", NOW.minusSeconds(1));

        assertThat(preApprovalSeen.get()).isNull();
        verify(store).close(eq(7L), eq(IdempotentRequestStatus.HELD), eq(IdempotentRequestStatus.FAILED), eq(422),
                anyString(), contains("expired"));
    }

    @Test
    void aRejectedCaseClosesTheRequestWithoutExecutingIt() {
        service.onReviewDecided(CASE, "REJECTED", null);

        assertThat(preApprovalSeen.get()).isNull();
        verify(store).close(eq(7L), eq(IdempotentRequestStatus.HELD), eq(IdempotentRequestStatus.REJECTED), eq(403),
                anyString(), anyString());
    }

    @Test
    void aRequestAlreadyReleasedByAnotherDeliveryIsLeftAlone() {
        when(store.lockHeld(7L)).thenReturn(Optional.empty());

        service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600));

        assertThat(preApprovalSeen.get()).isNull();
        verify(store, never()).complete(anyLong(), any(), anyInt(), anyString());
    }

    @Test
    void heldTransfersAreQueuedAgainWhenApprovedAndFailedWhenRejected() {
        Transfer approved = transfer(1L);
        when(transferRepository.findByScreeningIdAndStatus(CASE, TransferStatusEnum.HELD_FOR_REVIEW)).thenReturn(List.of(approved));
        service.onReviewDecided(CASE, "APPROVED", NOW.plusSeconds(3600));
        assertThat(approved.getStatus()).isEqualTo(TransferStatusEnum.PENDING);
        verify(transferPublisher).publish(1L);

        Transfer rejected = transfer(2L);
        when(transferRepository.findByScreeningIdAndStatus(CASE, TransferStatusEnum.HELD_FOR_REVIEW)).thenReturn(List.of(rejected));
        service.onReviewDecided(CASE, "REJECTED", null);
        assertThat(rejected.getStatus()).isEqualTo(TransferStatusEnum.FAILED);
        verify(transferPublisher, never()).publish(2L);
    }

    private static Transfer transfer(Long id) {
        Transfer t = new Transfer();
        t.setId(id);
        t.setStatus(TransferStatusEnum.HELD_FOR_REVIEW);
        t.setScreeningId(CASE);
        return t;
    }

    private static IdempotentRequest held() {
        return new IdempotentRequest(7L, "app", "key-1", "TEST_OP", "hash", "{\"account\":1,\"amount\":\"10.00\"}",
                IdempotentRequestStatus.HELD, 202, null, CASE, null, "corr-1", NOW, NOW);
    }
}
