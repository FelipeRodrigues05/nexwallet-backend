package dev.labs.nexwallet.split.dto;

import dev.labs.nexwallet.split.model.SplitRefund;
import dev.labs.nexwallet.split.model.SplitRefundLeg;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record SplitRefundResponseDTO(Long id, String chargeType, String chargeId, String paymentReference,
                                     Long payerAccountId, Long primaryAccountId, BigDecimal amount, String reason,
                                     List<Leg> legs, LocalDateTime createdAt) {

    /** {@code coveredAmount} is what the primary paid for this recipient, which it now owes the primary. */
    public record Leg(Long accountId, BigDecimal share, BigDecimal debited, BigDecimal coveredAmount, boolean primary) {
        public static Leg of(SplitRefundLeg l) {
            return new Leg(l.getRecipientAccountId(), l.getShareAmount(), l.getDebitedAmount(), l.getCoveredAmount(),
                    l.isPrimaryRecipient());
        }
    }

    public static SplitRefundResponseDTO of(SplitRefund r) {
        return new SplitRefundResponseDTO(r.getId(), r.getChargeType().name(), r.getChargeId(), r.getPaymentReference(),
                r.getPayerAccountId(), r.getPrimaryAccountId(), r.getAmount(), r.getReason(),
                r.getLegs().stream().map(Leg::of).toList(), r.getCreatedAt());
    }
}
