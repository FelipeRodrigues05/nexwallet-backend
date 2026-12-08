package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.pix.model.PixContact;

import java.time.LocalDateTime;

public record PixContactResponseDTO(
        Long id,
        String alias,
        String pixKey,
        int transferCount,
        LocalDateTime createdAt
) {
    public PixContactResponseDTO(PixContact contact) {
        this(
                contact.getId(),
                contact.getAlias(),
                contact.getPixKey(),
                contact.getTransferCount(),
                contact.getCreatedAt()
        );
    }
}
