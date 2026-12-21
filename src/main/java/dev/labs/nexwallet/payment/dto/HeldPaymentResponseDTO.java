package dev.labs.nexwallet.payment.dto;

import java.util.UUID;

/**
 * 202 Accepted body for a request held for compliance review. The bank keeps it and executes
 * it if the analyst approves; poll {@code statusUrl} (or resend with the same Idempotency-Key).
 */
public record HeldPaymentResponseDTO(
        String idempotencyKey,
        String operation,
        String status,
        UUID screeningId,
        String message,
        String statusUrl) {

    public static final String STATUS = "HELD_FOR_REVIEW";

    public static HeldPaymentResponseDTO of(String idempotencyKey, String operation, UUID screeningId) {
        return new HeldPaymentResponseDTO(idempotencyKey, operation, STATUS, screeningId,
                "Held for compliance review. It will be executed automatically if approved; no need to resend it.",
                "/payments/requests/" + idempotencyKey);
    }
}
