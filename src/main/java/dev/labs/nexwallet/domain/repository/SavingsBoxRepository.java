package dev.labs.nexwallet.domain.repository;

import dev.labs.nexwallet.domain.model.SavingsBox;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SavingsBoxRepository extends JpaRepository<SavingsBox, Long> {
    List<SavingsBox> findAllByAccountId(Long accountId);
}
