package dev.labs.nexwallet.account.dto;

import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import jakarta.validation.constraints.NotNull;

public record OpenAccountDTO(
        @NotNull Long userId,
        @NotNull AccountTypeEnum type
) {}
