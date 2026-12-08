package dev.labs.nexwallet.domain.dto.card;

import dev.labs.nexwallet.domain.enums.card.CardType;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record PurchaseDTO(
        @NotNull
        String cardNumber,

        @NotNull
        String cvv,

        @NotNull
        BigDecimal amount,

        @NotNull
        CardType cardType
) {
}
