package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.pix.enums.PixDevolutionStatus;
import dev.labs.nexwallet.pix.model.PixDevolution;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PixDevolutionResponseDTO(
        Long id,
        Long originalTransferId,
        Long requesterAccountId,
        BigDecimal amount,
        String reason,
        PixDevolutionStatus status,
        LocalDateTime createdAt
) {
    public PixDevolutionResponseDTO(PixDevolution devolution) {
        this(
                devolution.getId(),
                devolution.getOriginalTransferId(),
                devolution.getRequesterAccountId(),
                devolution.getAmount(),
                devolution.getReason(),
                devolution.getStatus(),
                devolution.getCreatedAt()
        );
    }
}
