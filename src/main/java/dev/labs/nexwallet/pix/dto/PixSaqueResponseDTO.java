package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.pix.enums.PixSaqueType;
import dev.labs.nexwallet.pix.model.PixSaque;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PixSaqueResponseDTO(
        Long id,
        Long accountId,
        PixSaqueType type,
        BigDecimal totalAmount,
        BigDecimal withdrawalAmount,
        LocalDateTime createdAt
) {
    public PixSaqueResponseDTO(PixSaque pixSaque) {
        this(
                pixSaque.getId(),
                pixSaque.getAccount().getId(),
                pixSaque.getType(),
                pixSaque.getTotalAmount(),
                pixSaque.getWithdrawalAmount(),
                pixSaque.getCreatedAt()
        );
    }
}
