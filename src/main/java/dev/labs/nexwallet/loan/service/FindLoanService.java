package dev.labs.nexwallet.loan.service;

import dev.labs.nexwallet.loan.dto.LoanInstallmentResponseDTO;
import dev.labs.nexwallet.loan.dto.LoanResponseDTO;
import dev.labs.nexwallet.loan.model.Loan;
import dev.labs.nexwallet.loan.repository.LoanInstallmentRepository;
import dev.labs.nexwallet.loan.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FindLoanService {

    private final LoanRepository loanRepository;
    private final LoanInstallmentRepository loanInstallmentRepository;

    public Loan getById(Long id) {
        return loanRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Loan not found: " + id));
    }

    public List<LoanResponseDTO> listByAccount(Long accountId) {
        return loanRepository.findByAccountId(accountId).stream()
                .map(LoanResponseDTO::new)
                .toList();
    }

    public List<LoanInstallmentResponseDTO> getInstallments(Long loanId) {
        return loanInstallmentRepository.findByLoanIdOrderByInstallmentNumber(loanId).stream()
                .map(LoanInstallmentResponseDTO::new)
                .toList();
    }
}
