package dev.labs.nexwallet.card.dto;

import dev.labs.nexwallet.card.enums.ChargebackStatus;
import dev.labs.nexwallet.card.model.Chargeback;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record ChargebackResponseDTO(
        Long id,
        String cardId,
        Long transactionId,
        BigDecimal amount,
        String reason,
        ChargebackStatus status,
        LocalDateTime createdAt
) {
    public ChargebackResponseDTO(Chargeback chargeback) {
        this(
                chargeback.getId(),
                chargeback.getCard().getId(),
                chargeback.getOriginalTransactionId(),
                chargeback.getAmount(),
                chargeback.getReason(),
                chargeback.getStatus(),
                chargeback.getCreatedAt()
        );
    }
}
