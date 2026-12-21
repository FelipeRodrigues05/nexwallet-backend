package dev.labs.nexwallet.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;
import dev.labs.nexwallet.common.exception.IdempotencyKeyReusedException;
import dev.labs.nexwallet.common.exception.IdempotentRequestInProgressException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.MovementRejectedException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import dev.labs.nexwallet.payment.dto.HeldPaymentResponseDTO;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequest;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequestStatus;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequestStore;
import dev.labs.nexwallet.payment.idempotency.PaymentRequestExecutor;
import dev.labs.nexwallet.payment.operation.OperationResult;
import dev.labs.nexwallet.payment.operation.ReleasableOperation;
import dev.labs.nexwallet.payment.operation.ReleasableOperations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentRequestExecutorTest {

    record Payload(Long account, String amount) {
    }

    @Mock private IdempotentRequestStore store;
    @Mock private NexWalletMetrics metrics;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final AtomicInteger executions = new AtomicInteger();
    private Function<Payload, OperationResult> behaviour = p -> OperationResult.ok(Map.of("paid", p.amount()));
    private PaymentRequestExecutor executor;

    @BeforeEach
    void setUp() {
        ReleasableOperation<Payload> operation = new ReleasableOperation<>() {
            public String name() { return "TEST_OP"; }
            public Class<Payload> payloadType() { return Payload.class; }
            public OperationResult execute(Payload payload) {
                executions.incrementAndGet();
                return behaviour.apply(payload);
            }
        };
        executor = new PaymentRequestExecutor(store, new ReleasableOperations(List.of(operation)), objectMapper, metrics);
        when(store.claim(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Optional.of(1L));
        when(store.complete(anyLong(), any(), anyInt(), anyString())).thenReturn(true);
    }

    @Test
    void executesOnceAndStoresTheResponse() {
        ResponseEntity<Object> response = executor.execute("TEST_OP", "key-1", new Payload(1L, "10.00"));

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getFirst("Idempotency-Key")).isEqualTo("key-1");
        assertThat(executions).hasValue(1);
        verify(store).complete(eq(1L), eq(IdempotentRequestStatus.PROCESSING), eq(200), eq("{\"paid\":\"10.00\"}"));
    }

    @Test
    void aHeldRequestIsKeptAndAnsweredWithAccepted() {
        UUID caseId = UUID.randomUUID();
        behaviour = p -> { throw new MovementUnderReviewException(new ScreeningDecision(caseId, 60, "REVIEW", List.of())); };

        ResponseEntity<Object> response = executor.execute("TEST_OP", "key-1", new Payload(1L, "10.00"));

        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).isEqualTo(HeldPaymentResponseDTO.of("key-1", "TEST_OP", caseId));
        verify(store).hold(1L, caseId);
        verify(metrics).paymentRequest("TEST_OP", "held");
    }

    @Test
    void aRejectedRequestIsRecordedAndRethrown() {
        behaviour = p -> { throw new MovementRejectedException(new ScreeningDecision(UUID.randomUUID(), 20, "REJECTED", List.of())); };

        assertThatThrownBy(() -> executor.execute("TEST_OP", "key-1", new Payload(1L, "10.00")))
                .isInstanceOf(MovementRejectedException.class);
        verify(store).close(eq(1L), eq(IdempotentRequestStatus.PROCESSING), eq(IdempotentRequestStatus.REJECTED),
                eq(403), anyString(), anyString());
    }

    @Test
    void anOrdinaryFailureFreesTheKeyForAFixedRetry() {
        behaviour = p -> { throw new InsufficientFundsException("no money"); };

        assertThatThrownBy(() -> executor.execute("TEST_OP", "key-1", new Payload(1L, "10.00")))
                .isInstanceOf(InsufficientFundsException.class);
        verify(store).release(1L);
        verify(store, never()).complete(anyLong(), any(), anyInt(), anyString());
    }

    @Test
    void aRetryWithTheSameKeyReplaysTheStoredResponseWithoutExecuting() throws Exception {
        Payload payload = new Payload(1L, "10.00");
        when(store.claim(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(store.find(anyString(), eq("key-1"))).thenReturn(Optional.of(row(IdempotentRequestStatus.COMPLETED, hashOf(payload), 200, "{\"paid\":\"10.00\"}")));

        ResponseEntity<Object> response = executor.execute("TEST_OP", "key-1", payload);

        assertThat(executions).hasValue(0);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getFirst("Idempotent-Replayed")).isEqualTo("true");
        assertThat(response.getBody().toString()).isEqualTo("{\"paid\":\"10.00\"}");
    }

    @Test
    void aRetryOfAHeldRequestGetsTheHeldAnswerAgain() throws Exception {
        Payload payload = new Payload(1L, "10.00");
        UUID caseId = UUID.randomUUID();
        when(store.claim(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Optional.empty());
        IdempotentRequest held = new IdempotentRequest(1L, "anonymous", "key-1", "TEST_OP", hashOf(payload), "{}",
                IdempotentRequestStatus.HELD, 202, null, caseId, null, null, Instant.now(), Instant.now());
        when(store.find(anyString(), eq("key-1"))).thenReturn(Optional.of(held));

        ResponseEntity<Object> response = executor.execute("TEST_OP", "key-1", payload);

        assertThat(executions).hasValue(0);
        assertThat(response.getStatusCode().value()).isEqualTo(202);
        assertThat(response.getBody()).isEqualTo(HeldPaymentResponseDTO.of("key-1", "TEST_OP", caseId));
    }

    @Test
    void theSameKeyWithADifferentPayloadIsRefused() {
        when(store.claim(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(store.find(anyString(), eq("key-1"))).thenReturn(Optional.of(row(IdempotentRequestStatus.COMPLETED, "other-hash", 200, "{}")));

        assertThatThrownBy(() -> executor.execute("TEST_OP", "key-1", new Payload(1L, "99.00")))
                .isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(executions).hasValue(0);
    }

    @Test
    void aCopyArrivingWhileTheFirstRunsIsRefused() throws Exception {
        Payload payload = new Payload(1L, "10.00");
        when(store.claim(anyString(), anyString(), anyString(), anyString(), anyString(), any())).thenReturn(Optional.empty());
        when(store.find(anyString(), eq("key-1"))).thenReturn(Optional.of(row(IdempotentRequestStatus.PROCESSING, hashOf(payload), null, null)));

        assertThatThrownBy(() -> executor.execute("TEST_OP", "key-1", payload))
                .isInstanceOf(IdempotentRequestInProgressException.class);
        assertThat(executions).hasValue(0);
    }

    @Test
    void aPaymentWithoutAKeyIsRefused() {
        // A generated key would not protect a client retrying after a timeout.
        assertThatThrownBy(() -> executor.execute("TEST_OP", null, new Payload(1L, "10.00")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Idempotency-Key");
        assertThatThrownBy(() -> executor.execute("TEST_OP", " ", new Payload(1L, "10.00")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(executions).hasValue(0);
    }

    @Test
    void anUnsafeKeyIsRejected() {
        assertThatThrownBy(() -> executor.execute("TEST_OP", "bad key\n", new Payload(1L, "10.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private String hashOf(Payload payload) throws Exception {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256")
                .digest(objectMapper.writeValueAsString(payload).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return java.util.HexFormat.of().formatHex(digest);
    }

    private static IdempotentRequest row(IdempotentRequestStatus status, String hash, Integer httpStatus, String body) {
        return new IdempotentRequest(1L, "anonymous", "key-1", "TEST_OP", hash, "{}", status, httpStatus, body,
                null, null, null, Instant.now(), Instant.now());
    }
}
