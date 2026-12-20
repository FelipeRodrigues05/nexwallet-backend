package dev.labs.nexwallet.split.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/** A recipient's share when emitting a charge: either a percentage or a fixed amount. */
public record SplitRuleDTO(
        @NotNull Long accountId,
        @DecimalMin(value = "0.01") @DecimalMax(value = "100.00") @Digits(integer = 3, fraction = 2) BigDecimal percentage,
        @DecimalMin(value = "0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount
) {
    @AssertTrue(message = "Each split rule needs either a percentage or an amount, not both")
    public boolean isOneKind() {
        return (percentage == null) != (amount == null);
    }
}
