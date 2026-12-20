package dev.labs.nexwallet.split.repository;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitSettlement;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SplitSettlementRepository extends JpaRepository<SplitSettlement, Long> {

    List<SplitSettlement> findByChargeTypeAndChargeIdOrderByIdAsc(ChargeType chargeType, String chargeId);
}
