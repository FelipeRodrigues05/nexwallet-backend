package dev.labs.nexwallet.pix.dto;

import dev.labs.nexwallet.split.dto.SplitRuleDTO;
import dev.labs.nexwallet.split.service.SplitService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

import dev.labs.nexwallet.pix.enums.PixQrCodeType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreatePixQrCodeDTO(
        @NotNull Long accountId,
        @NotBlank String pixKey,
        PixQrCodeType type,
        BigDecimal amount,
        String description,
        Integer expiryMinutes,
        /** Optional: shares of other accounts; the key's account receives the rest. */
        @Valid @Size(max = SplitService.MAX_RECIPIENTS) List<SplitRuleDTO> splits
) {
    /** A QR code without split. */
    public CreatePixQrCodeDTO(Long accountId, String pixKey, PixQrCodeType type, BigDecimal amount, String description,
                              Integer expiryMinutes) {
        this(accountId, pixKey, type, amount, description, expiryMinutes, null);
    }
}
