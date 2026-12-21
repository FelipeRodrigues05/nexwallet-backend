package dev.labs.nexwallet.loan.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.loan.dto.ApplyLoanDTO;
import dev.labs.nexwallet.loan.enums.LoanStatus;
import dev.labs.nexwallet.loan.model.Loan;
import dev.labs.nexwallet.loan.model.LoanInstallment;
import dev.labs.nexwallet.loan.repository.LoanInstallmentRepository;
import dev.labs.nexwallet.loan.repository.LoanRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import dev.labs.nexwallet.account.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ApplyLoanService {

    private static final int BASE_CREDIT_SCORE = 500;
    private static final BigDecimal HIGH_BALANCE_THRESHOLD = new BigDecimal("5000");
    private static final BigDecimal MEDIUM_BALANCE_THRESHOLD = new BigDecimal("1000");
    private static final int HIGH_BALANCE_BONUS = 150;
    private static final int MEDIUM_BALANCE_BONUS = 100;
    private static final int ACCOUNT_AGE_BONUS = 100;
    private static final int ACCOUNT_AGE_MONTHS = 6;
    private static final int MAX_CREDIT_SCORE = 1000;
    private static final int MIN_CREDIT_SCORE_FOR_APPROVAL = 400;
    // How much an account may owe at once, by credit score.
    private static final BigDecimal LIMIT_BELOW_600 = new BigDecimal("1000");
    private static final BigDecimal LIMIT_BELOW_700 = new BigDecimal("5000");
    private static final BigDecimal LIMIT_FROM_700 = new BigDecimal("20000");

    private final LoanRepository loanRepository;
    private final LoanInstallmentRepository loanInstallmentRepository;
    private final FindAccountService findAccountService;
    private final SimulateLoanService simulateLoanService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;
    private final AccountRepository accountRepository;

    /**
     * Money lent by the bank does not count as the customer's: otherwise each loan would raise
     * the score, and the limit, for the next one.
     */
    private int simulateCreditScore(Account account, BigDecimal outstanding) {
        int score = BASE_CREDIT_SCORE;
        BigDecimal ownBalance = account.getBalance().subtract(outstanding);

        if (ownBalance.compareTo(HIGH_BALANCE_THRESHOLD) > 0) {
            score += HIGH_BALANCE_BONUS;
        }
        if (ownBalance.compareTo(MEDIUM_BALANCE_THRESHOLD) > 0) {
            score += MEDIUM_BALANCE_BONUS;
        }
        if (account.getCreatedAt() != null && account.getCreatedAt().isBefore(LocalDateTime.now().minusMonths(ACCOUNT_AGE_MONTHS))) {
            score += ACCOUNT_AGE_BONUS;
        }

        return Math.min(MAX_CREDIT_SCORE, score);
    }

    static BigDecimal creditLimit(int score) {
        if (score < 600) return LIMIT_BELOW_600;
        if (score < 700) return LIMIT_BELOW_700;
        return LIMIT_FROM_700;
    }

    @Transactional
    public Loan apply(ApplyLoanDTO dto) {
        Account account = findAccountService.getById(dto.accountId());

        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new IllegalArgumentException("Account is not active");
        }
        if (account.getType() != AccountTypeEnum.CHECKING) {
            throw new IllegalArgumentException("Loans are only available for checking accounts");
        }

        // Locked: two applications at once would both see the same outstanding amount.
        accountRepository.lockById(account.getId());
        BigDecimal outstanding = loanRepository.outstandingPrincipal(account.getId());
        int creditScore = simulateCreditScore(account, outstanding);
        BigDecimal limit = creditLimit(creditScore);
        if (outstanding.add(dto.requestedAmount()).compareTo(limit) > 0) {
            throw new IllegalArgumentException("Credit limit exceeded: R$ %s available of R$ %s"
                    .formatted(limit.subtract(outstanding).max(BigDecimal.ZERO), limit));
        }

        if (creditScore < MIN_CREDIT_SCORE_FOR_APPROVAL) {
            Loan rejectedLoan = new Loan();
            rejectedLoan.setAccount(account);
            rejectedLoan.setType(dto.type());
            rejectedLoan.setRequestedAmount(dto.requestedAmount());
            rejectedLoan.setTotalInstallments(dto.totalInstallments());
            rejectedLoan.setStatus(LoanStatus.REJECTED);
            rejectedLoan.setCreditScoreAtApplication(creditScore);
            return loanRepository.save(rejectedLoan);
        }

        BigDecimal rate = simulateLoanService.getRate(creditScore);
        BigDecimal installmentAmount = simulateLoanService.calculateInstallment(
                dto.requestedAmount(), rate, dto.totalInstallments()
        );

        Loan loan = new Loan();
        loan.setAccount(account);
        loan.setType(dto.type());
        loan.setRequestedAmount(dto.requestedAmount());
        loan.setApprovedAmount(dto.requestedAmount());
        loan.setInterestRate(rate);
        loan.setTotalInstallments(dto.totalInstallments());
        loan.setPaidInstallments(0);
        loan.setInstallmentAmount(installmentAmount);
        loan.setStatus(LoanStatus.APPROVED);
        loan.setCreditScoreAtApplication(creditScore);

        Loan savedLoan = loanRepository.save(loan);

        List<LoanInstallment> installments = new ArrayList<>();
        for (int installmentIndex = 1; installmentIndex <= dto.totalInstallments(); installmentIndex++) {
            LoanInstallment installment = new LoanInstallment();
            installment.setLoan(savedLoan);
            installment.setInstallmentNumber(installmentIndex);
            installment.setAmount(installmentAmount);
            installment.setDueDate(LocalDate.now().plusMonths(installmentIndex));
            installment.setPaid(false);
            installments.add(installment);
        }
        loanInstallmentRepository.saveAll(installments);

        accountFundsService.addFunds(account.getId(), dto.requestedAmount());

        createTransactionService.record(new CreateTransactionDTO(
                account,
                TransactionTypeEnum.CREDIT,
                dto.requestedAmount(),
                "LOAN DISBURSEMENT #" + savedLoan.getId()
        ));

        savedLoan.setStatus(LoanStatus.ACTIVE);
        return loanRepository.save(savedLoan);
    }
}
