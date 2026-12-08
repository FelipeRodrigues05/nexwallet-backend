package dev.labs.nexwallet.card.dto;

import dev.labs.nexwallet.card.enums.CardType;
import jakarta.validation.constraints.NotNull;

public record CreateCardDTO(
        @NotNull Long accountId,
        @NotNull CardType cardType
) {}
