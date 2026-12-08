package dev.labs.nexwallet.transaction.dto;

import dev.labs.nexwallet.transaction.enums.TransactionStatusEnum;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;

import java.math.BigDecimal;
import java.time.LocalDate;

public record TransactionFilterDTO(
        Long accountId,
        TransactionTypeEnum type,
        TransactionStatusEnum status,
        LocalDate from,
        LocalDate to,
        BigDecimal minAmount,
        BigDecimal maxAmount,
        String description
) {}
