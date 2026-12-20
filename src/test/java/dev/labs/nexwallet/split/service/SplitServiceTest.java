package dev.labs.nexwallet.split.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.split.dto.SplitRuleDTO;
import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitRule;
import dev.labs.nexwallet.split.model.SplitSettlement;
import dev.labs.nexwallet.split.repository.SplitRuleRepository;
import dev.labs.nexwallet.split.repository.SplitSettlementRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SplitServiceTest {

    @Mock private SplitRuleRepository ruleRepository;
    @Mock private SplitSettlementRepository settlementRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;

    @InjectMocks private SplitService splitService;

    private Account payer;
    private Account issuer;
    private Account partner;

    @BeforeEach
    void setUp() {
        payer = account(1L);
        issuer = account(2L);
        partner = account(3L);
        when(findAccountService.getById(anyLong())).thenAnswer(inv -> account(inv.getArgument(0)));
        when(findAccountService.getById(3L)).thenReturn(partner);
    }

    private static Account account(Long id) {
        Account a = new Account();
        a.setId(id);
        a.setType(AccountTypeEnum.CHECKING);
        a.setStatus(AccountStatusEnum.ACTIVE);
        a.setBalance(new BigDecimal("1000.00"));
        return a;
    }

    private static SplitRuleDTO pct(long account, String p) {
        return new SplitRuleDTO(account, new BigDecimal(p), null);
    }

    private static SplitRuleDTO fixed(long account, String amount) {
        return new SplitRuleDTO(account, null, new BigDecimal(amount));
    }

    private static SplitRule rule(long account, String percentage, String fixed) {
        SplitRule r = new SplitRule();
        r.setRecipientAccountId(account);
        r.setPercentage(percentage == null ? null : new BigDecimal(percentage));
        r.setFixedAmount(fixed == null ? null : new BigDecimal(fixed));
        return r;
    }

    // ─── Rules ───────────────────────────────────────────────────────────────────

    @Test
    void saveRules_storesTheRulesInTheGivenOrder() {
        splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"), List.of(pct(3, "10"), fixed(4, "5.00")));

        ArgumentCaptor<SplitRule> saved = ArgumentCaptor.forClass(SplitRule.class);
        verify(ruleRepository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(SplitRule::getRecipientAccountId, SplitRule::getPosition)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(3L, 0), org.assertj.core.groups.Tuple.tuple(4L, 1));
    }

    @Test
    void saveRules_withoutSplitsStoresNothing() {
        splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"), null);
        verify(ruleRepository, never()).save(any());
    }

    @Test
    void saveRules_refusesTheIssuerAsARecipient() {
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"), List.of(pct(2, "10"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("issuer");
    }

    @Test
    void saveRules_refusesTheSameRecipientTwice() {
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"),
                List.of(pct(3, "10"), fixed(3, "1.00"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("twice");
    }

    @Test
    void saveRules_refusesAnInactiveRecipient() {
        partner.setStatus(AccountStatusEnum.BLOCKED);
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"), List.of(pct(3, "10"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("active");
    }

    @Test
    void saveRules_refusesMoreThanTenRecipients() {
        List<SplitRuleDTO> eleven = IntStream.rangeClosed(10, 20).mapToObj(i -> pct(i, "1")).toList();
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("100.00"), eleven))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("10");
    }

    @Test
    void saveRules_refusesPercentagesOverAHundred() {
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.PIX_QRCODE, "qr", 2L, null, List.of(pct(3, "60"), pct(4, "50"))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("100%");
    }

    @Test
    void saveRules_refusesFixedAmountsOverTheChargeAmount() {
        assertThatThrownBy(() -> splitService.saveRules(ChargeType.BOLETO, "7", 2L, new BigDecimal("10.00"), List.of(fixed(3, "10.01"))))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void saveRules_acceptsFixedAmountsOnAnOpenValueQrCode() {
        // Checked against the amount paid instead.
        splitService.saveRules(ChargeType.PIX_QRCODE, "qr", 2L, null, List.of(fixed(3, "50.00")));
        verify(ruleRepository).save(any());
    }

    // ─── Collection ──────────────────────────────────────────────────────────────

    @Test
    void collect_withoutRulesIsAPlainTransferToTheIssuer() {
        when(ruleRepository.findByChargeTypeAndChargeIdOrderByPositionAsc(ChargeType.BOLETO, "7")).thenReturn(List.of());

        splitService.collect(ChargeType.BOLETO, "7", "CODE", payer, issuer, new BigDecimal("100.00"), "paid", "received");

        verify(accountFundsService).transferFunds(1L, 2L, new BigDecimal("100.00"));
        verify(accountFundsService, never()).distributeFunds(anyLong(), any(), anyList());
        verify(settlementRepository, never()).save(any());
        verify(createTransactionService, times(2)).record(any());
        verify(createTransactionService, never()).create(any());
    }

    @Test
    @SuppressWarnings("unchecked")
    void collect_movesEverythingInOneCallAndRecordsEveryLeg() {
        when(ruleRepository.findByChargeTypeAndChargeIdOrderByPositionAsc(ChargeType.BOLETO, "7"))
                .thenReturn(List.of(rule(3, "10", null), rule(4, null, "25.00")));

        splitService.collect(ChargeType.BOLETO, "7", "CODE", payer, issuer, new BigDecimal("100.00"), "paid", "received");

        ArgumentCaptor<List<AccountFundsService.Credit>> credits = ArgumentCaptor.forClass(List.class);
        verify(accountFundsService).distributeFunds(org.mockito.ArgumentMatchers.eq(1L),
                org.mockito.ArgumentMatchers.eq(new BigDecimal("100.00")), credits.capture());
        assertThat(credits.getValue()).containsExactly(
                new AccountFundsService.Credit(2L, new BigDecimal("65.00")),
                new AccountFundsService.Credit(3L, new BigDecimal("10.00")),
                new AccountFundsService.Credit(4L, new BigDecimal("25.00")));
        verify(accountFundsService, never()).transferFunds(anyLong(), anyLong(), any());

        ArgumentCaptor<CreateTransactionDTO> records = ArgumentCaptor.forClass(CreateTransactionDTO.class);
        verify(createTransactionService, times(4)).record(records.capture());
        verify(createTransactionService, never()).create(any());
        assertThat(records.getAllValues()).extracting(CreateTransactionDTO::type)
                .containsExactly(TransactionTypeEnum.DEBIT, TransactionTypeEnum.CREDIT, TransactionTypeEnum.CREDIT, TransactionTypeEnum.CREDIT);

        ArgumentCaptor<SplitSettlement> settlements = ArgumentCaptor.forClass(SplitSettlement.class);
        verify(settlementRepository, times(3)).save(settlements.capture());
        assertThat(settlements.getAllValues()).extracting(SplitSettlement::getRecipientAccountId, SplitSettlement::isPrimaryRecipient)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(2L, true), org.assertj.core.groups.Tuple.tuple(3L, false),
                        org.assertj.core.groups.Tuple.tuple(4L, false));
    }

    @Test
    void collect_refusesAnOpenValuePaymentSmallerThanTheFixedShares() {
        when(ruleRepository.findByChargeTypeAndChargeIdOrderByPositionAsc(ChargeType.PIX_QRCODE, "qr"))
                .thenReturn(List.of(rule(3, null, "50.00")));

        assertThatThrownBy(() -> splitService.collect(ChargeType.PIX_QRCODE, "qr", "QR-1", payer, issuer,
                new BigDecimal("40.00"), "paid", "received"))
                .isInstanceOf(IllegalArgumentException.class);
        verify(accountFundsService, never()).distributeFunds(anyLong(), any(), anyList());
        verify(createTransactionService, never()).record(any());
    }
}
