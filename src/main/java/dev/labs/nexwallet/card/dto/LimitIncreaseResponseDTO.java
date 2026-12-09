package dev.labs.nexwallet.card.dto;

import dev.labs.nexwallet.card.enums.LimitIncreaseStatus;
import dev.labs.nexwallet.card.model.LimitIncreaseRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LimitIncreaseResponseDTO(
        Long id,
        BigDecimal currentLimit,
        BigDecimal requestedLimit,
        LimitIncreaseStatus status,
        LocalDateTime createdAt
) {
    public LimitIncreaseResponseDTO(LimitIncreaseRequest request) {
        this(
                request.getId(),
                request.getCurrentLimit(),
                request.getRequestedLimit(),
                request.getStatus(),
                request.getCreatedAt()
        );
    }
}
