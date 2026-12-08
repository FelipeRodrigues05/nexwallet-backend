package dev.labs.nexwallet.domain.dto.card;

import dev.labs.nexwallet.domain.enums.card.CardType;
import jakarta.validation.constraints.NotNull;

public record CreateCardDTO(
        @NotNull Long accountId,
        @NotNull CardType cardType
) {}
