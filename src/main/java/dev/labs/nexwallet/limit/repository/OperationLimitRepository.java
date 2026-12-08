package dev.labs.nexwallet.limit.repository;

import dev.labs.nexwallet.limit.enums.LimitType;
import dev.labs.nexwallet.limit.model.OperationLimit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OperationLimitRepository extends JpaRepository<OperationLimit, Long> {
    Optional<OperationLimit> findByUserIdAndLimitType(Long userId, LimitType type);
}
