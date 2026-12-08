package dev.labs.nexwallet.domain.repository;

import dev.labs.nexwallet.domain.model.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
}
