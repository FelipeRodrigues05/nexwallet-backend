package dev.labs.nexwallet.split.dto;

import java.math.BigDecimal;

/** One recipient's part of one payment. The primary recipient is the charge's issuer. */
public record SplitLeg(Long accountId, BigDecimal amount, boolean primary) {
}
