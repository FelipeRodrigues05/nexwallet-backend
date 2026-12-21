package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.SavingsBoxNotFoundException;
import dev.labs.nexwallet.savings.dto.SavingsBoxWithdrawDTO;
import dev.labs.nexwallet.savings.model.SavingsBox;
import dev.labs.nexwallet.savings.repository.SavingsBoxRepository;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SavingsBoxWithdrawServiceTest {

    @Mock private SavingsBoxRepository savingsBoxRepository;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private FindSavingsBoxService findSavingsBoxService;

    @InjectMocks private SavingsBoxWithdrawService savingsBoxWithdrawService;

    private Account account;
    private SavingsBox savingsBox;

    @BeforeEach
    void setUp() {
        account = new Account();
        account.setId(1L);
        account.setType(AccountTypeEnum.CHECKING);
        account.setStatus(AccountStatusEnum.ACTIVE);
        account.setBalance(new BigDecimal("1000.00"));

        savingsBox = new SavingsBox();
        savingsBox.setId(1L);
        savingsBox.setAccount(account);
        savingsBox.setName("Viagem Europa");
        savingsBox.setBalance(new BigDecimal("500.00"));
    }

    @Test
    void withdraw_shouldDecreaseBoxBalanceAndCreditAccount() {
        SavingsBoxWithdrawDTO dto = new SavingsBoxWithdrawDTO(new BigDecimal("200.00"));
        when(findSavingsBoxService.getById(1L)).thenReturn(savingsBox);
        when(savingsBoxRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SavingsBox result = savingsBoxWithdrawService.withdraw(1L, dto);

        assertThat(result.getBalance()).isEqualByComparingTo(new BigDecimal("300.00"));
        verify(accountFundsService).addFunds(1L, new BigDecimal("200.00"));
        verify(createTransactionService).record(argThat(tx -> tx.type() == TransactionTypeEnum.CREDIT));
        verify(createTransactionService, never()).create(any());
    }

    @Test
    void withdraw_shouldThrowWhenBoxBalanceInsufficient() {
        SavingsBoxWithdrawDTO dto = new SavingsBoxWithdrawDTO(new BigDecimal("9999.00"));
        when(findSavingsBoxService.getById(1L)).thenReturn(savingsBox);

        assertThatThrownBy(() -> savingsBoxWithdrawService.withdraw(1L, dto))
                .isInstanceOf(InsufficientFundsException.class);

        verify(accountFundsService, never()).addFunds(any(), any());
    }

    @Test
    void getById_shouldThrowWhenBoxNotFound() {
        when(findSavingsBoxService.getById(99L)).thenThrow(new SavingsBoxNotFoundException("Savings box with ID 99 not found"));

        assertThatThrownBy(() -> savingsBoxWithdrawService.withdraw(99L, new SavingsBoxWithdrawDTO(new BigDecimal("10.00"))))
                .isInstanceOf(SavingsBoxNotFoundException.class);
    }
}
