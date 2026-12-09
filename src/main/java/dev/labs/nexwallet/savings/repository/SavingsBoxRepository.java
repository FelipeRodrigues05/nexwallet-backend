package dev.labs.nexwallet.savings.repository;

import dev.labs.nexwallet.savings.model.SavingsBox;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SavingsBoxRepository extends JpaRepository<SavingsBox, Long> {
    List<SavingsBox> findAllByAccountId(Long accountId);
}
