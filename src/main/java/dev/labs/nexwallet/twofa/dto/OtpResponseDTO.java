package dev.labs.nexwallet.twofa.dto;

import java.time.LocalDateTime;

public record OtpResponseDTO(
        String message,
        LocalDateTime expiresAt
) {}
