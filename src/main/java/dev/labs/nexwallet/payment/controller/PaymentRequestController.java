package dev.labs.nexwallet.payment.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.payment.dto.PaymentRequestStatusDTO;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequest;
import dev.labs.nexwallet.payment.idempotency.IdempotentRequestStore;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Status of a money-moving request by its Idempotency-Key, e.g. one held for compliance review. */
@RestController
@RequestMapping("/payments/requests")
@RequiredArgsConstructor
public class PaymentRequestController {

    private final IdempotentRequestStore store;
    private final ObjectMapper objectMapper;

    @GetMapping("/{idempotencyKey}")
    public ResponseEntity<PaymentRequestStatusDTO> status(@PathVariable String idempotencyKey, Authentication auth) {
        String clientId = auth != null ? auth.getName() : "anonymous";
        return store.find(clientId, idempotencyKey)
                .map(this::toDto)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private PaymentRequestStatusDTO toDto(IdempotentRequest r) {
        try {
            return new PaymentRequestStatusDTO(r.idempotencyKey(), r.operation(),
                    r.status() == dev.labs.nexwallet.payment.idempotency.IdempotentRequestStatus.HELD ? "HELD_FOR_REVIEW" : r.status().name(),
                    r.screeningId(), r.httpStatus(),
                    r.responseBody() == null ? null : objectMapper.readTree(r.responseBody()),
                    r.failureReason(), r.createdAt(), r.updatedAt());
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }
}
