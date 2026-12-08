package dev.labs.nexwallet.domain.dto.transfer;

import dev.labs.nexwallet.domain.model.Account;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateTransferDTO(
        @NotNull
        Long fromAccount,

        @NotNull
        Long toAccount,

        @NotNull
        BigDecimal amount,

        String description
) {
}
