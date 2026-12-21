package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.split.dto.SplitLeg;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SplitCalculatorTest {

    private static final Long ISSUER = 1L;

    private static SplitCalculator.Rule pct(long account, String percentage) {
        return new SplitCalculator.Rule(account, new BigDecimal(percentage), null);
    }

    private static SplitCalculator.Rule fixed(long account, String amount) {
        return new SplitCalculator.Rule(account, null, new BigDecimal(amount));
    }

    private static BigDecimal sum(List<SplitLeg> legs) {
        return legs.stream().map(SplitLeg::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void theIssuerGetsWhatTheRulesLeave() {
        List<SplitLeg> legs = SplitCalculator.legs(new BigDecimal("100.00"), ISSUER, List.of(pct(2, "10"), fixed(3, "25.00")));

        assertThat(legs).containsExactly(
                new SplitLeg(ISSUER, new BigDecimal("65.00"), true),
                new SplitLeg(2L, new BigDecimal("10.00"), false),
                new SplitLeg(3L, new BigDecimal("25.00"), false));
    }

    @Test
    void percentagesRoundDownAndTheIssuerAbsorbsTheCents() {
        // A third of R$100 each: 33.33 + 33.33, the issuer gets 33.34.
        List<SplitLeg> legs = SplitCalculator.legs(new BigDecimal("100.00"), ISSUER, List.of(pct(2, "33.33"), pct(3, "33.33")));

        assertThat(legs.getFirst()).isEqualTo(new SplitLeg(ISSUER, new BigDecimal("33.34"), true));
        assertThat(sum(legs)).isEqualByComparingTo("100.00");
    }

    @Test
    void partsAlwaysAddUpToTheAmount() {
        for (String amount : List.of("0.01", "0.07", "1.00", "9.99", "123.45", "10000.01")) {
            List<SplitLeg> legs = SplitCalculator.legs(new BigDecimal(amount), ISSUER, List.of(pct(2, "17.5"), pct(3, "41.25")));
            assertThat(sum(legs)).as(amount).isEqualByComparingTo(amount);
            assertThat(legs).allSatisfy(l -> assertThat(l.amount().signum()).isPositive());
        }
    }

    @Test
    void aShareThatRoundsToZeroGetsNoLeg() {
        List<SplitLeg> legs = SplitCalculator.legs(new BigDecimal("0.05"), ISSUER, List.of(pct(2, "10")));

        assertThat(legs).containsExactly(new SplitLeg(ISSUER, new BigDecimal("0.05"), true));
    }

    @Test
    void whenTheRulesTakeEverythingTheIssuerGetsNoLeg() {
        List<SplitLeg> legs = SplitCalculator.legs(new BigDecimal("50.00"), ISSUER, List.of(fixed(2, "20.00"), pct(3, "60")));

        assertThat(legs).containsExactly(
                new SplitLeg(2L, new BigDecimal("20.00"), false),
                new SplitLeg(3L, new BigDecimal("30.00"), false));
    }

    @Test
    void rulesNeedingMoreThanTheAmountAreRefused() {
        assertThatThrownBy(() -> SplitCalculator.legs(new BigDecimal("30.00"), ISSUER, List.of(fixed(2, "20.00"), pct(3, "50"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("5.00");
    }

    // ─── Refunds ─────────────────────────────────────────────────────────────────

    private static SplitCalculator.Part part(long account, String received, String refunded) {
        return new SplitCalculator.Part(account, new BigDecimal(received), new BigDecimal(refunded));
    }

    private static BigDecimal sumShares(List<SplitCalculator.RefundShare> shares) {
        return shares.stream().map(SplitCalculator.RefundShare::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Test
    void aFullRefundReturnsExactlyWhatEachReceived() {
        // R$100 paid: issuer 65, partner 10, partner 25.
        List<SplitCalculator.RefundShare> shares = SplitCalculator.refundShares(new BigDecimal("100.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, ISSUER, List.of(part(2, "10.00", "0"), part(3, "25.00", "0")));

        assertThat(shares).containsExactly(
                new SplitCalculator.RefundShare(2L, new BigDecimal("10.00"), false),
                new SplitCalculator.RefundShare(3L, new BigDecimal("25.00"), false),
                new SplitCalculator.RefundShare(ISSUER, new BigDecimal("65.00"), true));
    }

    @Test
    void aPartialRefundIsProportionalAndTheIssuerAbsorbsTheCents() {
        // R$10 of R$100 back; a third went to the partner: 3.33, the issuer 6.67.
        List<SplitCalculator.RefundShare> shares = SplitCalculator.refundShares(new BigDecimal("10.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, ISSUER, List.of(part(2, "33.33", "0")));

        assertThat(shares).containsExactly(
                new SplitCalculator.RefundShare(2L, new BigDecimal("3.33"), false),
                new SplitCalculator.RefundShare(ISSUER, new BigDecimal("6.67"), true));
    }

    @Test
    void partialRefundsAddUpToTheFullRefund() {
        // Three refunds of R$33.33, 33.33 and 33.34 end exactly where a single full refund would.
        BigDecimal paid = new BigDecimal("100.00");
        BigDecimal refunded = BigDecimal.ZERO;
        BigDecimal partner2 = BigDecimal.ZERO;
        BigDecimal partner3 = BigDecimal.ZERO;
        for (String amount : List.of("33.33", "33.33", "33.34")) {
            List<SplitCalculator.RefundShare> shares = SplitCalculator.refundShares(new BigDecimal(amount), paid, refunded,
                    ISSUER, List.of(part(2, "17.00", partner2.toPlainString()), part(3, "41.00", partner3.toPlainString())));
            assertThat(sumShares(shares)).isEqualByComparingTo(amount);
            for (SplitCalculator.RefundShare s : shares) {
                if (s.accountId() == 2L) partner2 = partner2.add(s.amount());
                if (s.accountId() == 3L) partner3 = partner3.add(s.amount());
            }
            refunded = refunded.add(new BigDecimal(amount));
        }
        assertThat(partner2).isEqualByComparingTo("17.00");
        assertThat(partner3).isEqualByComparingTo("41.00");
    }

    @Test
    void tinyRefundsNeverAskMoreThanTheRefund() {
        // The rules left the issuer nothing: two partners of R$0.50. Cent by cent, each refund
        // stays exactly one cent even when the partners catch up on rounding.
        BigDecimal refunded = BigDecimal.ZERO;
        BigDecimal a = BigDecimal.ZERO;
        BigDecimal b = BigDecimal.ZERO;
        for (int i = 0; i < 100; i++) {
            List<SplitCalculator.RefundShare> shares = SplitCalculator.refundShares(new BigDecimal("0.01"),
                    new BigDecimal("1.00"), refunded, ISSUER,
                    List.of(part(2, "0.50", a.toPlainString()), part(3, "0.50", b.toPlainString())));
            assertThat(sumShares(shares)).isEqualByComparingTo("0.01");
            assertThat(shares).allSatisfy(s -> assertThat(s.amount().signum()).isPositive());
            for (SplitCalculator.RefundShare s : shares) {
                if (s.accountId() == 2L) a = a.add(s.amount());
                if (s.accountId() == 3L) b = b.add(s.amount());
            }
            refunded = refunded.add(new BigDecimal("0.01"));
        }
        assertThat(a).isLessThanOrEqualTo(new BigDecimal("0.50"));
        assertThat(b).isLessThanOrEqualTo(new BigDecimal("0.50"));
    }

    @Test
    void refundsBeyondWhatWasPaidAreRefused() {
        assertThatThrownBy(() -> SplitCalculator.refundShares(new BigDecimal("20.00"), new BigDecimal("100.00"),
                new BigDecimal("90.00"), ISSUER, List.of(part(2, "10.00", "9.00"))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10.00");
    }
}
