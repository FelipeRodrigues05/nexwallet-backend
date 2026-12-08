package dev.labs.nexwallet.transaction.dto;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateTransactionDTO(
        @NotNull Account account,
        @NotNull TransactionTypeEnum type,
        @NotNull BigDecimal amount,
        String description
) {}
