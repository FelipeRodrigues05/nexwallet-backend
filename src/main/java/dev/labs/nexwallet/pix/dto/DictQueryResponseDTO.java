package dev.labs.nexwallet.pix.dto;

public record DictQueryResponseDTO(
        String key,
        String keyType,
        String ownerName,
        String institution,
        Long accountId,
        String accountNumber
) {}
