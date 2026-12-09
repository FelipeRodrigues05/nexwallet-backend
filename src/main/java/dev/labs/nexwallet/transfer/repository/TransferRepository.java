package dev.labs.nexwallet.transfer.repository;

import dev.labs.nexwallet.transfer.model.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {
}
