package dev.labs.nexwallet.limit.dto;

import dev.labs.nexwallet.limit.enums.LimitType;
import dev.labs.nexwallet.limit.model.OperationLimit;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record LimitResponseDTO(
        LimitType limitType,
        BigDecimal maxAmount,
        LocalDateTime updatedAt
) {
    public LimitResponseDTO(OperationLimit limit) {
        this(limit.getLimitType(), limit.getMaxAmount(), limit.getUpdatedAt());
    }
}
