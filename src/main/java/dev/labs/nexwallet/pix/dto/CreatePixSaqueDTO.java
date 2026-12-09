package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.pix.enums.PixSaqueType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreatePixSaqueDTO(
        @NotNull Long accountId,
        @NotNull Long merchantAccountId,
        @NotNull @DecimalMin("0.01") BigDecimal withdrawalAmount,
        PixSaqueType type,
        BigDecimal purchaseAmount
) {}
