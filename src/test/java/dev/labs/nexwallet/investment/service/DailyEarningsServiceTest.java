package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.utils.IncomeCalculator;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Limit;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DailyEarningsServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private IncomeCalculator incomeCalculator;

    @Mock private PlatformTransactionManager transactionManager;

    private DailyEarningsService dailyEarningsService;

    @BeforeEach
    void setUp() {
        dailyEarningsService = new DailyEarningsService(
                accountRepository, createTransactionService, incomeCalculator, new TransactionTemplate(transactionManager));
    }

    private void givenInvestmentAccounts(List<Account> accounts) {
        when(accountRepository.findByTypeAndStatusAndIdGreaterThanOrderByIdAsc(
                eq(AccountTypeEnum.INVESTMENT), eq(AccountStatusEnum.ACTIVE), eq(0L), any(Limit.class)))
                .thenReturn(accounts);
    }

    @Test
    void processEarnings_shouldApplyEarningsToActiveAccounts() {
        Account activeInvestment = new Account();
        activeInvestment.setId(10L);
        activeInvestment.setStatus(AccountStatusEnum.ACTIVE);
        activeInvestment.setBalance(new BigDecimal("1000.00"));

        givenInvestmentAccounts(List.of(activeInvestment));
        when(incomeCalculator.daily()).thenReturn(0.001);

        dailyEarningsService.processEarnings();

        // 1000.00 * 0.001 = 1.00, credited once by the worker; the job leaves the balance alone.
        verify(createTransactionService).create(argThat(dto ->
                dto.type() == TransactionTypeEnum.CREDIT && dto.amount().compareTo(new BigDecimal("1.00")) == 0));
        verify(accountRepository, never()).saveAll(any());
        org.assertj.core.api.Assertions.assertThat(activeInvestment.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void processEarnings_shouldSkipAccountsWithZeroBalance() {
        Account emptyInvestment = new Account();
        emptyInvestment.setId(10L);
        emptyInvestment.setStatus(AccountStatusEnum.ACTIVE);
        emptyInvestment.setBalance(BigDecimal.ZERO);

        givenInvestmentAccounts(List.of(emptyInvestment));

        dailyEarningsService.processEarnings();

        verify(createTransactionService, never()).create(any());
    }

    @Test
    void processEarnings_shouldSkipEarningsThatRoundToZero() {
        Account tinyInvestment = new Account();
        tinyInvestment.setId(10L);
        tinyInvestment.setStatus(AccountStatusEnum.ACTIVE);
        tinyInvestment.setBalance(new BigDecimal("0.50"));

        givenInvestmentAccounts(List.of(tinyInvestment));
        when(incomeCalculator.daily()).thenReturn(0.001);

        dailyEarningsService.processEarnings();

        verify(createTransactionService, never()).create(any());
    }

    @Test
    void processEarnings_shouldSkipWhenNoActiveAccounts() {
        givenInvestmentAccounts(List.of());

        dailyEarningsService.processEarnings();

        verify(createTransactionService, never()).create(any());
        verify(accountRepository, never()).saveAll(any());
    }
}
