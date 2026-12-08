package dev.labs.nexwallet.scheduling.dto;

import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentType;
import dev.labs.nexwallet.scheduling.model.ScheduledPayment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record ScheduledPaymentResponseDTO(
        Long id,
        Long fromAccountId,
        ScheduledPaymentType type,
        BigDecimal amount,
        String targetIdentifier,
        String description,
        LocalDate scheduledDate,
        ScheduledPaymentStatus status,
        LocalDateTime executedAt
) {
    public ScheduledPaymentResponseDTO(ScheduledPayment payment) {
        this(
                payment.getId(),
                payment.getFromAccountId(),
                payment.getType(),
                payment.getAmount(),
                payment.getTargetIdentifier(),
                payment.getDescription(),
                payment.getScheduledDate(),
                payment.getStatus(),
                payment.getExecutedAt()
        );
    }
}
