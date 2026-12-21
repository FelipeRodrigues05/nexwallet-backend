package dev.labs.nexwallet.split.repository;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitSettlement;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface SplitSettlementRepository extends JpaRepository<SplitSettlement, Long> {

    List<SplitSettlement> findByChargeTypeAndChargeIdOrderByIdAsc(ChargeType chargeType, String chargeId);

    /** The parts of one payment, locked: refunds of the same payment run one at a time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SplitSettlement s WHERE s.paymentReference = :reference ORDER BY s.id")
    List<SplitSettlement> lockByPaymentReference(@Param("reference") String paymentReference);
}
