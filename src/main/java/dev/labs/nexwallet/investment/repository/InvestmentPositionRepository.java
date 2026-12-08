package dev.labs.nexwallet.investment.repository;

import dev.labs.nexwallet.investment.model.InvestmentPosition;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface InvestmentPositionRepository extends JpaRepository<InvestmentPosition, Long> {

    List<InvestmentPosition> findByAccountIdAndActiveTrue(Long accountId);

    Optional<InvestmentPosition> findByIdAndAccountId(Long id, Long accountId);
}
