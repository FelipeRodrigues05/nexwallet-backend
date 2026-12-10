package dev.labs.nexwallet.card.dto;

import java.math.BigDecimal;

public record CashbackSummaryDTO(
        String cardId,
        BigDecimal pendingCashback,
        BigDecimal totalRecords
) {}
