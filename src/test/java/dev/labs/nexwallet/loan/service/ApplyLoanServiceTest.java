package dev.labs.nexwallet.loan.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.loan.dto.ApplyLoanDTO;
import dev.labs.nexwallet.loan.enums.LoanStatus;
import dev.labs.nexwallet.loan.enums.LoanType;
import dev.labs.nexwallet.loan.model.Loan;
import dev.labs.nexwallet.loan.repository.LoanInstallmentRepository;
import dev.labs.nexwallet.loan.repository.LoanRepository;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApplyLoanServiceTest {

    @Mock private LoanRepository loanRepository;
    @Mock private LoanInstallmentRepository loanInstallmentRepository;
    @Mock private FindAccountService findAccountService;
    @Mock private SimulateLoanService simulateLoanService;
    @Mock private AccountFundsService accountFundsService;
    @Mock private CreateTransactionService createTransactionService;
    @Mock private dev.labs.nexwallet.account.repository.AccountRepository accountRepository;

    @InjectMocks private ApplyLoanService applyLoanService;

    private Account account;

    @BeforeEach
    void setUp() {
        account = new Account();
        account.setId(1L);
        account.setType(AccountTypeEnum.CHECKING);
        account.setStatus(AccountStatusEnum.ACTIVE);
        account.setBalance(new BigDecimal("10000.00"));
        account.setCreatedAt(LocalDateTime.now().minusMonths(12));
        org.mockito.Mockito.lenient().when(loanRepository.outstandingPrincipal(1L)).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void apply_shouldRefuseALoanBeyondTheCreditLimit() {
        // A new customer with no money of their own: score 500, limit R$1,000.
        account.setBalance(BigDecimal.ZERO);
        account.setCreatedAt(LocalDateTime.now());
        when(findAccountService.getById(1L)).thenReturn(account);

        assertThatThrownBy(() -> applyLoanService.apply(new ApplyLoanDTO(1L, LoanType.PERSONAL, new BigDecimal("1000.01"), 6)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Credit limit exceeded");
        verify(accountFundsService, never()).addFunds(any(), any());
    }

    @Test
    void apply_shouldCountLoansAlreadyOwedAgainstTheLimit() {
        // R$900 owed, all of it still in the account: it is the bank's money, not the customer's.
        account.setBalance(new BigDecimal("900.00"));
        account.setCreatedAt(LocalDateTime.now());
        when(findAccountService.getById(1L)).thenReturn(account);
        when(loanRepository.outstandingPrincipal(1L)).thenReturn(new BigDecimal("900.00"));

        assertThatThrownBy(() -> applyLoanService.apply(new ApplyLoanDTO(1L, LoanType.PERSONAL, new BigDecimal("500.00"), 6)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("R$ 100.00 available");
        verify(accountRepository).lockById(1L);
    }

    @Test
    void creditLimit_growsWithTheScore() {
        assertThat(ApplyLoanService.creditLimit(500)).isEqualByComparingTo("1000");
        assertThat(ApplyLoanService.creditLimit(650)).isEqualByComparingTo("5000");
        assertThat(ApplyLoanService.creditLimit(850)).isEqualByComparingTo("20000");
    }

    @Test
    void apply_shouldApproveAndDisburseFunds() {
        ApplyLoanDTO dto = new ApplyLoanDTO(1L, LoanType.PERSONAL, new BigDecimal("5000.00"), 12);

        Loan savedLoan = new Loan();
        savedLoan.setId(1L);
        savedLoan.setStatus(LoanStatus.ACTIVE);

        when(findAccountService.getById(1L)).thenReturn(account);
        when(simulateLoanService.getRate(anyInt())).thenReturn(new BigDecimal("0.025"));
        when(simulateLoanService.calculateInstallment(any(), any(), anyInt())).thenReturn(new BigDecimal("950.00"));
        when(loanRepository.save(any())).thenReturn(savedLoan);

        Loan result = applyLoanService.apply(dto);

        assertThat(result.getStatus()).isEqualTo(LoanStatus.ACTIVE);
        verify(accountFundsService).addFunds(1L, new BigDecimal("5000.00"));
        verify(createTransactionService).record(any());
        verify(createTransactionService, never()).create(any());
    }

    @Test
    void apply_shouldRejectWhenAccountBlocked() {
        account.setStatus(AccountStatusEnum.BLOCKED);
        ApplyLoanDTO dto = new ApplyLoanDTO(1L, LoanType.PERSONAL, new BigDecimal("5000.00"), 12);

        when(findAccountService.getById(1L)).thenReturn(account);

        assertThatThrownBy(() -> applyLoanService.apply(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not active");
    }

    @Test
    void apply_shouldRejectWhenAccountNotChecking() {
        account.setType(AccountTypeEnum.SAVINGS);
        ApplyLoanDTO dto = new ApplyLoanDTO(1L, LoanType.PERSONAL, new BigDecimal("5000.00"), 12);

        when(findAccountService.getById(1L)).thenReturn(account);

        assertThatThrownBy(() -> applyLoanService.apply(dto))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("checking accounts");
    }
}
