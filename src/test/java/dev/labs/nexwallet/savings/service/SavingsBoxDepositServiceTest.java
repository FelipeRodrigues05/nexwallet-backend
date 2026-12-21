package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.savings.dto.SavingsBoxDepositDTO;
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
class SavingsBoxDepositServiceTest {

    @Mock private SavingsBoxRepository savingsBoxRepository;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private FindSavingsBoxService findSavingsBoxService;

    @InjectMocks private SavingsBoxDepositService savingsBoxDepositService;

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
    void deposit_shouldIncreaseBoxBalanceAndDebitAccount() {
        SavingsBoxDepositDTO dto = new SavingsBoxDepositDTO(new BigDecimal("300.00"));
        when(findSavingsBoxService.getById(1L)).thenReturn(savingsBox);
        when(savingsBoxRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SavingsBox result = savingsBoxDepositService.deposit(1L, dto);

        assertThat(result.getBalance()).isEqualByComparingTo(new BigDecimal("800.00"));
        verify(accountFundsService).subtractFunds(1L, new BigDecimal("300.00"));
        verify(createTransactionService).record(argThat(tx -> tx.type() == TransactionTypeEnum.DEBIT));
        verify(createTransactionService, never()).create(any());
    }

    @Test
    void deposit_shouldThrowWhenAccountIsBlocked() {
        account.setStatus(AccountStatusEnum.BLOCKED);
        SavingsBoxDepositDTO dto = new SavingsBoxDepositDTO(new BigDecimal("100.00"));
        when(findSavingsBoxService.getById(1L)).thenReturn(savingsBox);

        assertThatThrownBy(() -> savingsBoxDepositService.deposit(1L, dto))
                .isInstanceOf(InvalidAccountException.class);
    }
}
