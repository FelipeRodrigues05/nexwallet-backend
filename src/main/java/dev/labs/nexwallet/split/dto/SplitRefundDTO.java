package dev.labs.nexwallet.split.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * A refund of a split payment, requested by the charge's issuer. {@code paymentReference} is
 * the boleto's code or the reference of a QR code payment, as {@code GET /splits/...} lists it.
 */
public record SplitRefundDTO(
        @NotBlank @Size(max = 64) String paymentReference,
        @NotNull Long requesterAccountId,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 8, fraction = 2) BigDecimal amount,
        @Size(max = 255) String reason
) {
}
