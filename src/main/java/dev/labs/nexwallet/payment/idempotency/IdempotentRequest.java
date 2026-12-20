package dev.labs.nexwallet.payment.idempotency;

import java.time.Instant;
import java.util.UUID;

/** A row of {@code idempotent_requests}. Payload and response are JSON text. */
public record IdempotentRequest(
        long id,
        String clientId,
        String idempotencyKey,
        String operation,
        String requestHash,
        String requestPayload,
        IdempotentRequestStatus status,
        Integer httpStatus,
        String responseBody,
        UUID screeningId,
        String failureReason,
        String correlationId,
        Instant createdAt,
        Instant updatedAt) {
}
