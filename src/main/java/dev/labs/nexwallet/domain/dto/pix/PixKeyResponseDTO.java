package dev.labs.nexwallet.domain.dto.pix;

import dev.labs.nexwallet.domain.enums.pix.PixKeyType;
import dev.labs.nexwallet.domain.model.PixKey;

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
