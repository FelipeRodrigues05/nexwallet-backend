package dev.labs.nexwallet.investment.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record RedeemInvestmentDTO(
        @NotNull Long userId,
        @NotNull @DecimalMin("0.01") BigDecimal amount
) {}
