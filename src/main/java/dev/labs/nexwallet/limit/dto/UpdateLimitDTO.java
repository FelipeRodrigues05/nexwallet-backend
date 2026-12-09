package dev.labs.nexwallet.limit.dto;

import dev.labs.nexwallet.limit.enums.LimitType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record UpdateLimitDTO(
        @NotNull LimitType limitType,
        @NotNull @DecimalMin("0.01") BigDecimal maxAmount
) {}
