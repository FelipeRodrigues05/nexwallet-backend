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
}
