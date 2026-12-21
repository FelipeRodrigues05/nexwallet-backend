package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.messaging.AccountEventPublisher;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.ScreeningDecision;
import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import dev.labs.nexwallet.common.exception.ComplianceUnavailableException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.MovementRejectedException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.user.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountFundsServiceTest {

    @Mock private EntityManager entityManager;
    @Mock private FindAccountService findAccountService;
    @Mock private Query lockQuery;
    @Mock private ComplianceScreeningClient screeningClient;
    @Mock private AccountEventPublisher accountEventPublisher;
    @Mock private dev.labs.nexwallet.common.observability.NexWalletMetrics metrics;

    @InjectMocks private AccountFundsService accountFundsService;

    private Account account;
    private Account other;

    @BeforeEach
    void setUp() {
        account = account(1L, "1000.00");
        other = account(2L, "100.00");
        when(findAccountService.getById(1L)).thenReturn(account);
        when(findAccountService.getById(2L)).thenReturn(other);
        when(entityManager.createNativeQuery(anyString())).thenReturn(lockQuery);
        when(lockQuery.setParameter(eq("ids"), any())).thenReturn(lockQuery);
    }

    private static Account account(Long id, String balance) {
        Account a = new Account();
        a.setId(id);
        a.setType(AccountTypeEnum.CHECKING);
        a.setStatus(AccountStatusEnum.ACTIVE);
        a.setBalance(new BigDecimal(balance));
        User owner = new User();
        owner.setId(id * 100);
        a.setUser(owner);
        return a;
    }

    private void givenLockedRows(Long... ids) {
        when(lockQuery.getResultList()).thenReturn(List.of((Object[]) ids));
    }

    @Test
    void subtractFunds_shouldThrowWhenAmountIsZero() {
        assertThatThrownBy(() -> accountFundsService.subtractFunds(1L, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subtractFunds_shouldThrowWhenAmountIsNegative() {
        assertThatThrownBy(() -> accountFundsService.subtractFunds(1L, new BigDecimal("-10.00")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void subtractFunds_shouldThrowWhenInsufficientBalance() {
        givenLockedRows(1L);

        assertThatThrownBy(() -> accountFundsService.subtractFunds(1L, new BigDecimal("9999.00")))
                .isInstanceOf(InsufficientFundsException.class);
    }

    @Test
    void addFunds_shouldThrowWhenAmountIsZero() {
        assertThatThrownBy(() -> accountFundsService.addFunds(1L, BigDecimal.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void addFunds_shouldLockThenRefreshBeforeChangingTheBalance() {
        givenLockedRows(1L);

        accountFundsService.addFunds(1L, new BigDecimal("50.00"));

        InOrder order = inOrder(lockQuery, entityManager);
        order.verify(lockQuery).getResultList();
        order.verify(entityManager).refresh(account);
        assertThat(account.getBalance()).isEqualByComparingTo("1050.00");
    }

    @Test
    void subtractFunds_shouldChangeTheBalanceAfterLocking() {
        givenLockedRows(1L);

        accountFundsService.subtractFunds(1L, new BigDecimal("50.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("950.00");
    }

    @Test
    void addFunds_shouldThrowWhenTheAccountRowDoesNotExist() {
        givenLockedRows();

        assertThatThrownBy(() -> accountFundsService.addFunds(1L, new BigDecimal("50.00")))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void transferFunds_shouldLockBothRowsInAscendingIdOrderWhateverTheDirection() {
        givenLockedRows(1L, 2L);

        accountFundsService.transferFunds(2L, 1L, new BigDecimal("40.00"));

        verify(entityManager).createNativeQuery(eq(
                "SELECT id FROM accounts WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE"));
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(lockQuery).setParameter(eq("ids"), ids.capture());
        assertThat(ids.getValue()).containsExactly(1L, 2L);
        assertThat(other.getBalance()).isEqualByComparingTo("60.00");
        assertThat(account.getBalance()).isEqualByComparingTo("1040.00");
    }

    @Test
    void transferFunds_shouldCreditADifferentAmountWhenAFeeIsKept() {
        givenLockedRows(1L, 2L);

        accountFundsService.transferFunds(1L, 2L, new BigDecimal("100.00"), new BigDecimal("98.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("900.00");
        assertThat(other.getBalance()).isEqualByComparingTo("198.00");
        // Outside a transaction there is nothing to wait for: counted right away, by the debited amount.
        verify(metrics).moneyMoved("transfer", new BigDecimal("100.00"));
    }

    @Test
    void transferFunds_shouldChangeNothingWhenTheSourceHasInsufficientFunds() {
        givenLockedRows(1L, 2L);

        assertThatThrownBy(() -> accountFundsService.transferFunds(2L, 1L, new BigDecimal("500.00")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(other.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
        verify(metrics, never()).moneyMoved(anyString(), any());
    }

    @Test
    void transferFunds_shouldHandleTheSameAccountOnBothSides() {
        givenLockedRows(1L);

        accountFundsService.transferFunds(1L, 1L, new BigDecimal("100.00"), new BigDecimal("98.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("998.00");
    }

    // ─── Compliance gate ─────────────────────────────────────────────────────────

    private static ScreeningDecision decision(int score, String decision) {
        return new ScreeningDecision(UUID.randomUUID(), score, decision, List.of());
    }

    @Test
    void addFunds_shouldScreenTheCreditBeforeLocking() {
        givenLockedRows(1L);

        accountFundsService.addFunds(1L, new BigDecimal("50.00"));

        InOrder order = inOrder(screeningClient, lockQuery);
        order.verify(screeningClient).screen(eq(new BigDecimal("50.00")), isNull(), eq(account));
        order.verify(lockQuery).getResultList();
    }

    @Test
    void transferFunds_shouldScreenBothSidesWithTheDebitedAmount() {
        givenLockedRows(1L, 2L);

        accountFundsService.transferFunds(1L, 2L, new BigDecimal("100.00"), new BigDecimal("98.00"));

        verify(screeningClient).screen(new BigDecimal("100.00"), account, other);
    }

    @Test
    void rejectedMovement_shouldLockNothingChangeNothingAndPublishNothing() {
        when(screeningClient.screen(any(), any(), any())).thenThrow(new MovementRejectedException(decision(30, "REJECTED")));

        assertThatThrownBy(() -> accountFundsService.transferFunds(1L, 2L, new BigDecimal("100.00")))
                .isInstanceOf(MovementRejectedException.class)
                .hasMessageContaining("risk score 30");

        verify(lockQuery, never()).getResultList();
        verifyNoInteractions(accountEventPublisher);
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(other.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void heldMovement_shouldChangeNothing() {
        when(screeningClient.screen(any(), any(), any())).thenThrow(new MovementUnderReviewException(decision(65, "REVIEW")));

        assertThatThrownBy(() -> accountFundsService.subtractFunds(1L, new BigDecimal("10.00")))
                .isInstanceOf(MovementUnderReviewException.class);

        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
        verifyNoInteractions(accountEventPublisher);
    }

    @Test
    void complianceUnavailable_shouldFailClosed() {
        when(screeningClient.screen(any(), any(), any()))
                .thenThrow(new ComplianceUnavailableException("timed out", null));

        assertThatThrownBy(() -> accountFundsService.addFunds(1L, new BigDecimal("10.00")))
                .isInstanceOf(ComplianceUnavailableException.class);

        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void transferFunds_shouldPublishOneSignedBalanceEventPerAccountAfterFlushing() {
        givenLockedRows(1L, 2L);

        accountFundsService.transferFunds(1L, 2L, new BigDecimal("100.00"), new BigDecimal("98.00"));

        InOrder order = inOrder(entityManager, accountEventPublisher);
        order.verify(entityManager).flush();
        order.verify(accountEventPublisher).balanceChanged(account, new BigDecimal("-100.00"));
        order.verify(accountEventPublisher).balanceChanged(other, new BigDecimal("98.00"));
    }

    // ─── Split payments ──────────────────────────────────────────────────────────

    private static AccountFundsService.Credit credit(long account, String amount) {
        return new AccountFundsService.Credit(account, new BigDecimal(amount));
    }

    @Test
    @SuppressWarnings("unchecked")
    void distributeFunds_screensOnceAndMovesEveryPartUnderOneLock() {
        Account third = account(3L, "0.00");
        when(findAccountService.getById(3L)).thenReturn(third);
        givenLockedRows(1L, 2L, 3L);

        accountFundsService.distributeFunds(1L, new BigDecimal("100.00"), List.of(credit(3L, "70.00"), credit(2L, "30.00")));

        ArgumentCaptor<List<ComplianceScreeningClient.SplitCredit>> screened = ArgumentCaptor.forClass(List.class);
        verify(screeningClient).screenSplit(eq(new BigDecimal("100.00")), eq(account), screened.capture());
        assertThat(screened.getValue()).extracting(c -> c.account().getId(), ComplianceScreeningClient.SplitCredit::amount)
                .containsExactly(org.assertj.core.groups.Tuple.tuple(3L, new BigDecimal("70.00")),
                        org.assertj.core.groups.Tuple.tuple(2L, new BigDecimal("30.00")));
        verify(screeningClient, never()).screen(any(), any(), any());

        verify(lockQuery).getResultList();
        ArgumentCaptor<Collection<Long>> ids = ArgumentCaptor.forClass(Collection.class);
        verify(lockQuery).setParameter(eq("ids"), ids.capture());
        assertThat(ids.getValue()).containsExactly(1L, 2L, 3L);

        assertThat(account.getBalance()).isEqualByComparingTo("900.00");
        assertThat(other.getBalance()).isEqualByComparingTo("130.00");
        assertThat(third.getBalance()).isEqualByComparingTo("70.00");
        verify(metrics).moneyMoved("split", new BigDecimal("100.00"));
    }

    @Test
    void distributeFunds_changesNothingWhenThePayerCannotCoverTheTotal() {
        Account third = account(3L, "0.00");
        when(findAccountService.getById(3L)).thenReturn(third);
        givenLockedRows(1L, 2L, 3L);

        assertThatThrownBy(() -> accountFundsService.distributeFunds(1L, new BigDecimal("1500.00"),
                List.of(credit(2L, "1000.00"), credit(3L, "500.00"))))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
        assertThat(other.getBalance()).isEqualByComparingTo("100.00");
        assertThat(third.getBalance()).isEqualByComparingTo("0.00");
    }

    @Test
    void distributeFunds_locksNothingWhenTheSplitIsHeldForReview() {
        when(findAccountService.getById(3L)).thenReturn(account(3L, "0.00"));
        when(screeningClient.screenSplit(any(), any(), any()))
                .thenThrow(new MovementUnderReviewException(decision(60, "REVIEW")));

        assertThatThrownBy(() -> accountFundsService.distributeFunds(1L, new BigDecimal("100.00"),
                List.of(credit(2L, "60.00"), credit(3L, "40.00"))))
                .isInstanceOf(MovementUnderReviewException.class);
        verify(lockQuery, never()).getResultList();
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void distributeFunds_refusesPartsThatDoNotAddUpToTheTotal() {
        assertThatThrownBy(() -> accountFundsService.distributeFunds(1L, new BigDecimal("100.00"), List.of(credit(2L, "99.99"))))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(screeningClient);
    }

    @Test
    void distributeFunds_refusesThePayerOrARepeatedRecipient() {
        assertThatThrownBy(() -> accountFundsService.distributeFunds(1L, new BigDecimal("10.00"),
                List.of(credit(1L, "5.00"), credit(2L, "5.00"))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> accountFundsService.distributeFunds(1L, new BigDecimal("10.00"),
                List.of(credit(2L, "5.00"), credit(2L, "5.00"))))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(screeningClient);
    }

    // ─── Split refunds ───────────────────────────────────────────────────────────

    private static AccountFundsService.Share share(long account, String amount) {
        return new AccountFundsService.Share(account, new BigDecimal(amount));
    }

    @Test
    void collectFunds_takesEachShareAndCreditsTheTotal() {
        Account payer = account(9L, "0.00");
        Account partner = account(3L, "50.00");
        when(findAccountService.getById(9L)).thenReturn(payer);
        when(findAccountService.getById(3L)).thenReturn(partner);
        givenLockedRows(1L, 3L, 9L);

        List<AccountFundsService.Collected> collected = accountFundsService.collectFunds(9L, 1L,
                List.of(share(3L, "20.00"), share(1L, "80.00")));

        assertThat(partner.getBalance()).isEqualByComparingTo("30.00");
        assertThat(account.getBalance()).isEqualByComparingTo("920.00");
        assertThat(payer.getBalance()).isEqualByComparingTo("100.00");
        assertThat(collected).containsExactly(
                new AccountFundsService.Collected(3L, new BigDecimal("20.00"), new BigDecimal("20.00"), BigDecimal.ZERO),
                new AccountFundsService.Collected(1L, new BigDecimal("80.00"), new BigDecimal("80.00"), BigDecimal.ZERO));
        verify(screeningClient).screen(new BigDecimal("100.00"), null, payer);
        verify(metrics).moneyMoved("refund", new BigDecimal("100.00"));
    }

    @Test
    void collectFunds_theGuarantorPaysTheShareOfARecipientWithoutFunds() {
        Account payer = account(9L, "0.00");
        Account broke = account(3L, "5.00");
        Account closed = account(4L, "500.00");
        closed.setStatus(AccountStatusEnum.CLOSED);
        when(findAccountService.getById(9L)).thenReturn(payer);
        when(findAccountService.getById(3L)).thenReturn(broke);
        when(findAccountService.getById(4L)).thenReturn(closed);
        givenLockedRows(1L, 3L, 4L, 9L);

        List<AccountFundsService.Collected> collected = accountFundsService.collectFunds(9L, 1L,
                List.of(share(3L, "20.00"), share(4L, "30.00"), share(1L, "50.00")));

        assertThat(broke.getBalance()).isEqualByComparingTo("5.00");
        assertThat(closed.getBalance()).isEqualByComparingTo("500.00");
        assertThat(account.getBalance()).isEqualByComparingTo("900.00");
        assertThat(payer.getBalance()).isEqualByComparingTo("100.00");
        assertThat(collected).containsExactly(
                new AccountFundsService.Collected(3L, new BigDecimal("20.00"), BigDecimal.ZERO, new BigDecimal("20.00")),
                new AccountFundsService.Collected(4L, new BigDecimal("30.00"), BigDecimal.ZERO, new BigDecimal("30.00")),
                new AccountFundsService.Collected(1L, new BigDecimal("50.00"), new BigDecimal("100.00"), BigDecimal.ZERO));
    }

    @Test
    void collectFunds_changesNothingWhenTheGuarantorCannotCoverIt() {
        Account payer = account(9L, "0.00");
        Account broke = account(3L, "0.00");
        Account partner = account(4L, "100.00");
        account.setBalance(new BigDecimal("10.00"));
        when(findAccountService.getById(9L)).thenReturn(payer);
        when(findAccountService.getById(3L)).thenReturn(broke);
        when(findAccountService.getById(4L)).thenReturn(partner);
        givenLockedRows(1L, 3L, 4L, 9L);

        assertThatThrownBy(() -> accountFundsService.collectFunds(9L, 1L,
                List.of(share(4L, "30.00"), share(3L, "20.00"))))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(partner.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getBalance()).isEqualByComparingTo("10.00");
        assertThat(payer.getBalance()).isEqualByComparingTo("0.00");
        verify(accountEventPublisher, never()).balanceChanged(any(), any());
    }

    @Test
    void collectFunds_refusesTheDestinationAmongTheShares() {
        assertThatThrownBy(() -> accountFundsService.collectFunds(2L, 1L, List.of(share(2L, "10.00"))))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(screeningClient);
    }
}
