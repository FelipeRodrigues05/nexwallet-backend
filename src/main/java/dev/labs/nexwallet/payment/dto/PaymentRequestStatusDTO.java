package dev.labs.nexwallet.payment.dto;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/** Where a money-moving request stands, for GET /payments/requests/{idempotencyKey}. */
public record PaymentRequestStatusDTO(
        String idempotencyKey,
        String operation,
        String status,
        UUID screeningId,
        Integer httpStatus,
        JsonNode response,
        String failureReason,
        Instant createdAt,
        Instant updatedAt) {
}
