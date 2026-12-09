package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountFundsServiceTest {

    @Mock private EntityManager entityManager;
    @Mock private FindAccountService findAccountService;
    @Mock private Query lockQuery;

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
    }

    @Test
    void transferFunds_shouldChangeNothingWhenTheSourceHasInsufficientFunds() {
        givenLockedRows(1L, 2L);

        assertThatThrownBy(() -> accountFundsService.transferFunds(2L, 1L, new BigDecimal("500.00")))
                .isInstanceOf(InsufficientFundsException.class);

        assertThat(other.getBalance()).isEqualByComparingTo("100.00");
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void transferFunds_shouldHandleTheSameAccountOnBothSides() {
        givenLockedRows(1L);

        accountFundsService.transferFunds(1L, 1L, new BigDecimal("100.00"), new BigDecimal("98.00"));

        assertThat(account.getBalance()).isEqualByComparingTo("998.00");
    }
}
