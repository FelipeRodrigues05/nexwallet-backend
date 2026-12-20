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

    /** Back to the order the issuer gave the rules in. */
    private static List<SplitLeg> order(List<SplitLeg> legs, List<Rule> rules) {
        List<SplitLeg> ordered = new ArrayList<>(legs.size());
        for (Rule rule : rules) {
            legs.stream().filter(l -> l.accountId().equals(rule.accountId())).findFirst().ifPresent(ordered::add);
        }
        return ordered;
    }
}
