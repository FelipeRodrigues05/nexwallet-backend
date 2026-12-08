package dev.labs.nexwallet.domain.dto.client;

import dev.labs.nexwallet.domain.model.Client;

import java.time.LocalDateTime;

public record ClientResponseDTO(
        String id,
        String clientId,
        String name,
        boolean active,
        LocalDateTime createdAt
) {
    public ClientResponseDTO(Client client) {
        this(client.getId(), client.getClientId(), client.getName(), client.isActive(), client.getCreatedAt());
    }
}
