package dev.labs.nexwallet.account.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record WithdrawDTO(
        @NotNull Long userId,
        @NotNull @DecimalMin("0.01") BigDecimal amount
) {}
