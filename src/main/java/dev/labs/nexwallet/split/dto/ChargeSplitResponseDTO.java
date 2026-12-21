package dev.labs.nexwallet.split.dto;

import dev.labs.nexwallet.split.model.SplitRule;
import dev.labs.nexwallet.split.model.SplitSettlement;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** A charge's split rules and what each of its payments distributed. */
public record ChargeSplitResponseDTO(String chargeType, String chargeId, Long primaryAccountId,
                                     List<Rule> rules, List<Settlement> settlements) {

    public record Rule(Long accountId, BigDecimal percentage, BigDecimal amount) {
        public static Rule of(SplitRule r) {
            return new Rule(r.getRecipientAccountId(), r.getPercentage(), r.getFixedAmount());
        }
    }

    public record Settlement(String paymentReference, Long payerAccountId, Long accountId, BigDecimal amount,
                             boolean primary, LocalDateTime createdAt) {
        public static Settlement of(SplitSettlement s) {
            return new Settlement(s.getPaymentReference(), s.getPayerAccountId(), s.getRecipientAccountId(),
                    s.getAmount(), s.isPrimaryRecipient(), s.getCreatedAt());
        }
    }
}
