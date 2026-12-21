package dev.labs.nexwallet.payment.idempotency;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.common.exception.ErrorResponseDTO;
import dev.labs.nexwallet.common.exception.IdempotencyKeyReusedException;
import dev.labs.nexwallet.common.exception.IdempotentRequestInProgressException;
import dev.labs.nexwallet.common.exception.MovementRejectedException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.common.observability.CorrelationId;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import dev.labs.nexwallet.payment.dto.HeldPaymentResponseDTO;
import dev.labs.nexwallet.payment.operation.OperationResult;
import dev.labs.nexwallet.payment.operation.ReleasableOperation;
import dev.labs.nexwallet.payment.operation.ReleasableOperations;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

/**
 * Runs a money-moving request at most once per (client, {@code Idempotency-Key}) and keeps
 * the ones the compliance-engine holds for review.
 *
 * <ul>
 *   <li>Executed: the response is stored and replayed to any retry with the same key.</li>
 *   <li>Held for review: the request is stored as HELD and answered with 202 Accepted.
 *       {@code ComplianceReleaseService} executes it if the analyst approves, so the client
 *       never has to resend it.</li>
 *   <li>Rejected by compliance: stored and answered with 403, also on retries.</li>
 *   <li>Any other failure (validation, not found, insufficient funds): nothing is kept, so the
 *       client may fix the request and resend it with the same key.</li>
 * </ul>
 *
 * <p>Without the header a key is generated, so a held request can still be followed through
 * the status URL in the 202 response. Not transactional itself: the operation runs in its own
 * transaction, and the bookkeeping is written after it commits or rolls back.
 */
@Component
public class PaymentRequestExecutor {

    public static final String HEADER = "Idempotency-Key";
    public static final String REPLAYED_HEADER = "Idempotent-Replayed";

    private static final Logger log = LoggerFactory.getLogger(PaymentRequestExecutor.class);

    private final IdempotentRequestStore store;
    private final ReleasableOperations operations;
    private final ObjectMapper objectMapper;
    private final NexWalletMetrics metrics;

    public PaymentRequestExecutor(IdempotentRequestStore store, ReleasableOperations operations,
                                  ObjectMapper objectMapper, NexWalletMetrics metrics) {
        this.store = store;
        this.operations = operations;
        this.objectMapper = objectMapper;
        this.metrics = metrics;
    }

    public <P> ResponseEntity<Object> execute(String operationName, String idempotencyKey, P payload) {
        ReleasableOperation<P> operation = operations.get(operationName);
        String clientId = currentClient();
        // Required: without it, a client retrying after a timeout would pay a second time.
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new IllegalArgumentException("The " + HEADER + " header is required for payments");
        }
        String key = requireValidKey(idempotencyKey);
        String payloadJson = toJson(payload);
        String hash = sha256(payloadJson);

        Optional<Long> claimed = store.claim(clientId, key, operationName, hash, payloadJson, CorrelationId.current());
        if (claimed.isEmpty()) {
            IdempotentRequest existing = store.find(clientId, key)
                    .orElseThrow(() -> new IdempotentRequestInProgressException("Idempotency-Key " + key + " is being released, retry"));
            return replay(existing, operationName, hash);
        }
        long id = claimed.get();

        OperationResult result;
        try {
            result = operation.execute(payload);
        } catch (MovementUnderReviewException held) {
            UUID screeningId = held.getDecision().screeningId();
            store.hold(id, screeningId);
            metrics.paymentRequest(operationName, "held");
            log.info("Payment held for compliance review: operation={} key={} screeningId={}", operationName, key, screeningId);
            return ResponseEntity.status(HttpStatus.ACCEPTED).header(HEADER, key)
                    .body(HeldPaymentResponseDTO.of(key, operationName, screeningId));
        } catch (MovementRejectedException rejected) {
            store.close(id, IdempotentRequestStatus.PROCESSING, IdempotentRequestStatus.REJECTED, 403,
                    toJson(error(HttpStatus.FORBIDDEN, rejected.getMessage())), rejected.getMessage());
            metrics.paymentRequest(operationName, "rejected");
            throw rejected;
        } catch (RuntimeException e) {
            store.release(id);
            throw e;
        }

        if (!store.complete(id, IdempotentRequestStatus.PROCESSING, result.httpStatus(), toJson(result.body()))) {
            log.error("Payment executed but its idempotency record {} could not be completed", id);
        }
        metrics.paymentRequest(operationName, "completed");
        return ResponseEntity.status(result.httpStatus()).header(HEADER, key).body(result.body());
    }

    private ResponseEntity<Object> replay(IdempotentRequest existing, String operationName, String hash) {
        if (!existing.operation().equals(operationName) || !existing.requestHash().equals(hash)) {
            throw new IdempotencyKeyReusedException(
                    "Idempotency-Key " + existing.idempotencyKey() + " was already used for a different request");
        }
        if (existing.status() == IdempotentRequestStatus.PROCESSING) {
            throw new IdempotentRequestInProgressException(
                    "A request with Idempotency-Key " + existing.idempotencyKey() + " is still being processed");
        }
        metrics.paymentRequest(operationName, "replayed");
        ResponseEntity.BodyBuilder response = ResponseEntity.status(existing.httpStatus() == null ? 200 : existing.httpStatus())
                .header(HEADER, existing.idempotencyKey())
                .header(REPLAYED_HEADER, "true");
        if (existing.status() == IdempotentRequestStatus.HELD) {
            return response.body(HeldPaymentResponseDTO.of(existing.idempotencyKey(), operationName, existing.screeningId()));
        }
        return response.body(readTree(existing.responseBody()));
    }

    static ErrorResponseDTO error(HttpStatus status, String message) {
        return ErrorResponseDTO.builder()
                .timestamp(LocalDateTime.now())
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .build();
    }

    private static String requireValidKey(String key) {
        if (!CorrelationId.isAcceptable(key)) {
            throw new IllegalArgumentException("Idempotency-Key must be 1-64 characters of letters, digits, '.', '_', ':' or '-'");
        }
        return key;
    }

    private static String currentClient() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getName() != null ? auth.getName() : "anonymous";
    }

    private Object readTree(String json) {
        try {
            return json == null ? null : objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Stored response is not JSON", e);
        }
    }

    String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize " + value.getClass().getSimpleName(), e);
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
