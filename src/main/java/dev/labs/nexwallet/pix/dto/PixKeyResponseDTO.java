package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.pix.enums.PixKeyType;
import dev.labs.nexwallet.pix.model.PixKey;

import java.time.LocalDateTime;

public record PixKeyResponseDTO(
        String id,
        Long accountId,
        PixKeyType type,
        String key,
        LocalDateTime createdAt
) {
    public PixKeyResponseDTO(PixKey pixKey) {
        this(
                pixKey.getId(),
                pixKey.getAccount().getId(),
                pixKey.getType(),
                pixKey.getKey(),
                pixKey.getCreatedAt()
        );
    }
}
