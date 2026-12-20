package dev.labs.nexwallet.boleto.dto;

import dev.labs.nexwallet.split.dto.SplitRuleDTO;
import dev.labs.nexwallet.split.service.SplitService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;

public record EmitBoletoDTO(
        @NotNull Long issuerAccountId,
        String payerDocument,
        @NotNull @DecimalMin("0.01") BigDecimal amount,
        @NotBlank String description,
        @NotNull LocalDate dueDate,
        /** Optional: shares of other accounts; the issuer receives the rest. */
        @Valid @Size(max = SplitService.MAX_RECIPIENTS) List<SplitRuleDTO> splits
) {
    /** A boleto without split. */
    public EmitBoletoDTO(Long issuerAccountId, String payerDocument, BigDecimal amount, String description, LocalDate dueDate) {
        this(issuerAccountId, payerDocument, amount, description, dueDate, null);
    }
}
