package dev.labs.nexwallet.compliance.repository;

import dev.labs.nexwallet.compliance.enums.AmlFlagStatus;
import dev.labs.nexwallet.compliance.model.AmlFlag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AmlFlagRepository extends JpaRepository<AmlFlag, Long> {
    List<AmlFlag> findByAccountIdAndStatus(Long accountId, AmlFlagStatus status);
    List<AmlFlag> findByStatus(AmlFlagStatus status);
}
