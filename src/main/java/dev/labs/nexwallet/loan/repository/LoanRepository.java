package dev.labs.nexwallet.loan.repository;

import dev.labs.nexwallet.loan.enums.LoanStatus;
import dev.labs.nexwallet.loan.model.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    List<Loan> findByAccountId(Long accountId);

    List<Loan> findByStatus(LoanStatus status);
}
