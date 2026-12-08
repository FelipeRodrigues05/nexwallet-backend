package dev.labs.nexwallet.domain.dto.transaction;

import dev.labs.nexwallet.domain.enums.transaction.TransactionTypeEnum;
import dev.labs.nexwallet.domain.model.Account;
import jakarta.validation.constraints.NotNull;
import org.springframework.lang.NonNull;

import java.math.BigDecimal;

public record CreateTransactionDTO(
        @NotNull
        Account account,

        @NotNull
        TransactionTypeEnum type,

        @NotNull
        BigDecimal amount,
        String description
) {
}
