package dev.labs.nexwallet.compliance.dto;

import dev.labs.nexwallet.compliance.enums.KycStatus;
import dev.labs.nexwallet.compliance.model.KycRecord;

import java.time.LocalDateTime;

public record KycResponseDTO(
        Long userId,
        KycStatus status,
        LocalDateTime submittedAt,
        LocalDateTime reviewedAt
) {
    public KycResponseDTO(KycRecord record) {
        this(record.getUserId(), record.getStatus(), record.getSubmittedAt(), record.getReviewedAt());
    }
}
