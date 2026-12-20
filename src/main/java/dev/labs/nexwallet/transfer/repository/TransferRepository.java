package dev.labs.nexwallet.transfer.repository;

import dev.labs.nexwallet.transfer.enums.TransferStatusEnum;
import dev.labs.nexwallet.transfer.model.Transfer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    List<Transfer> findByScreeningIdAndStatus(UUID screeningId, TransferStatusEnum status);
}
