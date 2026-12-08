package dev.labs.nexwallet.domain.dto.account;

import dev.labs.nexwallet.domain.enums.account.AccountTypeEnum;
import jakarta.validation.constraints.NotNull;

public record OpenAccountDTO(
        @NotNull
        Long userId,

        @NotNull
        AccountTypeEnum type
) {
}
