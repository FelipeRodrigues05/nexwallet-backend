package dev.labs.nexwallet.loan.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.loan.dto.PayInstallmentDTO;
import dev.labs.nexwallet.loan.enums.LoanStatus;
import dev.labs.nexwallet.loan.model.Loan;
import dev.labs.nexwallet.loan.model.LoanInstallment;
import dev.labs.nexwallet.loan.repository.LoanInstallmentRepository;
import dev.labs.nexwallet.loan.repository.LoanRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class PayLoanInstallmentService {

    private final LoanRepository loanRepository;
    private final LoanInstallmentRepository loanInstallmentRepository;
    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    public LoanInstallment pay(PayInstallmentDTO dto) {
        Loan loan = loanRepository.findById(dto.loanId())
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + dto.loanId()));

        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw new IllegalArgumentException("Loan is not active (status: " + loan.getStatus() + ")");
        }

        Account account = findAccountService.getById(dto.accountId());

        if (!account.getId().equals(loan.getAccount().getId())) {
            throw new IllegalArgumentException("Account does not belong to this loan");
        }

        LoanInstallment installment = loanInstallmentRepository
                .findByLoanIdAndInstallmentNumber(dto.loanId(), dto.installmentNumber())
                .orElseThrow(() -> new IllegalArgumentException("Installment not found: #" + dto.installmentNumber()));

        if (installment.isPaid()) {
            throw new IllegalArgumentException("Installment already paid");
        }

        if (account.getBalance().compareTo(installment.getAmount()) < 0) {
            throw new InsufficientFundsException("Insufficient funds to pay installment");
        }

        accountFundsService.subtractFunds(dto.accountId(), installment.getAmount());

        createTransactionService.create(new CreateTransactionDTO(
                account,
                TransactionTypeEnum.DEBIT,
                installment.getAmount(),
                "LOAN INSTALLMENT #" + dto.installmentNumber() + " - Loan #" + dto.loanId()
        ));

        installment.setPaid(true);
        installment.setPaidAt(LocalDateTime.now());
        loanInstallmentRepository.save(installment);

        loan.setPaidInstallments(loan.getPaidInstallments() + 1);

        if (loan.getPaidInstallments() == loan.getTotalInstallments()) {
            loan.setStatus(LoanStatus.PAID_OFF);
        }

        loanRepository.save(loan);

        return installment;
    }
}
