package dev.labs.nexwallet.loan.repository;

import java.math.BigDecimal;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import dev.labs.nexwallet.loan.enums.LoanStatus;
import dev.labs.nexwallet.loan.model.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    List<Loan> findByAccountId(Long accountId);

    List<Loan> findByStatus(LoanStatus status);

    /** Principal lent to the account and not yet paid off. */
    @Query("select coalesce(sum(l.approvedAmount), 0) from Loan l where l.account.id = :accountId "
            + "and l.status in (dev.labs.nexwallet.loan.enums.LoanStatus.APPROVED, dev.labs.nexwallet.loan.enums.LoanStatus.ACTIVE)")
    BigDecimal outstandingPrincipal(@Param("accountId") Long accountId);
}
