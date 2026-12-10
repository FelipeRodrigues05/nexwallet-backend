package dev.labs.nexwallet.openfinance.dto;

import java.math.BigDecimal;

public record AccountDataResponseDTO(
        Long accountId,
        String accountNumber,
        String accountType,
        BigDecimal balance,
        String ownerName
) {}
