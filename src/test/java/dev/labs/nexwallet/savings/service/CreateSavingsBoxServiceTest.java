package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.savings.dto.CreateSavingsBoxDTO;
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
class CreateSavingsBoxServiceTest {

    @Mock private SavingsBoxRepository savingsBoxRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;

    @InjectMocks private CreateSavingsBoxService createSavingsBoxService;

    private Account account;

    @BeforeEach
    void setUp() {
        account = new Account();
        account.setId(1L);
        account.setType(AccountTypeEnum.CHECKING);
        account.setStatus(AccountStatusEnum.ACTIVE);
        account.setBalance(new BigDecimal("1000.00"));
    }

    @Test
    void create_shouldCreateBoxWithZeroBalanceWhenNoInitialAmount() {
        CreateSavingsBoxDTO dto = new CreateSavingsBoxDTO(1L, "Viagem", "https://img.com/viagem.jpg", null);
        when(findAccountService.getById(1L)).thenReturn(account);
        when(savingsBoxRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SavingsBox result = createSavingsBoxService.create(dto);

        assertThat(result.getBalance()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(result.getName()).isEqualTo("Viagem");
        verify(accountFundsService, never()).subtractFunds(any(), any());
        verify(createTransactionService, never()).record(any());
        verify(createTransactionService, never()).create(any());
    }

    @Test
    void create_shouldDeductInitialAmountFromAccount() {
        CreateSavingsBoxDTO dto = new CreateSavingsBoxDTO(1L, "Viagem", "https://img.com/viagem.jpg", new BigDecimal("200.00"));
        when(findAccountService.getById(1L)).thenReturn(account);
        when(savingsBoxRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        SavingsBox result = createSavingsBoxService.create(dto);

        assertThat(result.getBalance()).isEqualByComparingTo(new BigDecimal("200.00"));
        verify(accountFundsService).subtractFunds(1L, new BigDecimal("200.00"));
        verify(createTransactionService).record(argThat(tx -> tx.type() == TransactionTypeEnum.DEBIT));
        verify(createTransactionService, never()).create(any());
    }

    @Test
    void create_shouldThrowWhenAccountIsBlocked() {
        account.setStatus(AccountStatusEnum.BLOCKED);
        CreateSavingsBoxDTO dto = new CreateSavingsBoxDTO(1L, "Viagem", "https://img.com/viagem.jpg", null);
        when(findAccountService.getById(1L)).thenReturn(account);

        assertThatThrownBy(() -> createSavingsBoxService.create(dto))
                .isInstanceOf(InvalidAccountException.class);
    }
}
