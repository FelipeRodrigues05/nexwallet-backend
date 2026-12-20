package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.split.dto.SplitLeg;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Turns a payment's amount and its charge's rules into what each recipient receives.
 *
 * <p>Fixed amounts are taken first, then each percentage of the whole amount rounded down to
 * the cent; the primary recipient (the issuer) gets the rest, so the parts always add up to
 * the amount exactly and the issuer absorbs every rounding cent. A recipient whose part rounds
 * to zero gets no leg. Rules that need more than the amount are refused.
 */
public final class SplitCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    /** A rule as the calculator needs it: exactly one of percentage or fixedAmount. */
    public record Rule(Long accountId, BigDecimal percentage, BigDecimal fixedAmount) {
    }

    private SplitCalculator() {
    }

    /** Legs with the primary first, then the recipients in rule order. */
    public static List<SplitLeg> legs(BigDecimal amount, Long primaryAccountId, List<Rule> rules) {
        BigDecimal total = amount.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal remaining = total;
        List<SplitLeg> recipients = new ArrayList<>(rules.size());
        for (Rule rule : rules) {
            if (rule.fixedAmount() == null) continue;
            BigDecimal part = rule.fixedAmount().setScale(2, RoundingMode.UNNECESSARY);
            remaining = remaining.subtract(part);
            recipients.add(new SplitLeg(rule.accountId(), part, false));
        }
        for (Rule rule : rules) {
            if (rule.percentage() == null) continue;
            BigDecimal part = total.multiply(rule.percentage()).divide(HUNDRED, 2, RoundingMode.DOWN);
            remaining = remaining.subtract(part);
            recipients.add(new SplitLeg(rule.accountId(), part, false));
        }
        if (remaining.signum() < 0) {
            throw new IllegalArgumentException(
                    "Split rules need R$ %s more than the amount of R$ %s".formatted(remaining.negate(), total));
        }

        List<SplitLeg> legs = new ArrayList<>(recipients.size() + 1);
        if (remaining.signum() > 0) legs.add(new SplitLeg(primaryAccountId, remaining, true));
        for (SplitLeg leg : order(recipients, rules)) {
            if (leg.amount().signum() > 0) legs.add(leg);
        }
        return legs;
    }

    /** One recipient's part of a past payment and how much of it was refunded already. */
    public record Part(Long accountId, BigDecimal received, BigDecimal refunded) {
    }

    /** What one account returns in a refund; the primary's share is last. */
    public record RefundShare(Long accountId, BigDecimal amount, boolean primary) {
    }

    /**
     * Splits a refund of {@code amount} among the recipients of a payment in proportion to what
     * each received, counting the refunds already made ({@code alreadyRefunded} in total), so
     * several partial refunds add up to the same proportions as one full refund.
     *
     * <p>Each recipient returns its proportion of everything refunded so far, rounded down to the
     * cent, minus what it already returned. The primary returns the rest: it absorbs the rounding
     * cents, also when the rules left it no part of the payment.
     *
     * @param parts the payment's recipients other than the primary
     * @param paid  the whole payment, the primary's part included
     */
    public static List<RefundShare> refundShares(BigDecimal amount, BigDecimal paid, BigDecimal alreadyRefunded,
                                                 Long primaryAccountId, List<Part> parts) {
        BigDecimal refund = amount.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal refundedAfter = alreadyRefunded.add(refund);
        if (refundedAfter.compareTo(paid) > 0) {
            throw new IllegalArgumentException("Refund of R$ %s exceeds the R$ %s still refundable of this payment"
                    .formatted(refund, paid.subtract(alreadyRefunded)));
        }
        List<BigDecimal> shares = new ArrayList<>(parts.size());
        BigDecimal sum = BigDecimal.ZERO;
        for (Part part : parts) {
            BigDecimal target = refundedAfter.multiply(part.received()).divide(paid, 2, RoundingMode.DOWN);
            BigDecimal share = target.subtract(part.refunded()).max(BigDecimal.ZERO);
            shares.add(share);
            sum = sum.add(share);
        }
        // Catching up on cents rounded away by earlier refunds can ask for more than this refund;
        // the largest shares give a cent back until it fits. The next refunds catch up again.
        BigDecimal cent = new BigDecimal("0.01");
        while (sum.compareTo(refund) > 0) {
            int largest = 0;
            for (int i = 1; i < shares.size(); i++) {
                if (shares.get(i).compareTo(shares.get(largest)) > 0) largest = i;
            }
            shares.set(largest, shares.get(largest).subtract(cent));
            sum = sum.subtract(cent);
        }

        List<RefundShare> out = new ArrayList<>(parts.size() + 1);
        for (int i = 0; i < parts.size(); i++) {
            if (shares.get(i).signum() > 0) out.add(new RefundShare(parts.get(i).accountId(), shares.get(i), false));
        }
        BigDecimal primary = refund.subtract(sum);
        if (primary.signum() > 0) out.add(new RefundShare(primaryAccountId, primary, true));
        return out;
    }

    /** Back to the order the issuer gave the rules in. */
    private static List<SplitLeg> order(List<SplitLeg> legs, List<Rule> rules) {
        List<SplitLeg> ordered = new ArrayList<>(legs.size());
        for (Rule rule : rules) {
            legs.stream().filter(l -> l.accountId().equals(rule.accountId())).findFirst().ifPresent(ordered::add);
        }
        return ordered;
    }
}
