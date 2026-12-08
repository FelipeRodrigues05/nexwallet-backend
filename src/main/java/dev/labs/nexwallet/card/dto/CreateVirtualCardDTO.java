package dev.labs.nexwallet.card.dto;

import jakarta.validation.constraints.NotNull;

public record CreateVirtualCardDTO(
        @NotNull Long accountId
) {}
