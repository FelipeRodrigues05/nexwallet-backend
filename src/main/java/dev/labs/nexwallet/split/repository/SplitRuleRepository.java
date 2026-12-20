package dev.labs.nexwallet.split.repository;

import dev.labs.nexwallet.split.enums.ChargeType;
import dev.labs.nexwallet.split.model.SplitRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SplitRuleRepository extends JpaRepository<SplitRule, Long> {

    List<SplitRule> findByChargeTypeAndChargeIdOrderByPositionAsc(ChargeType chargeType, String chargeId);
}
