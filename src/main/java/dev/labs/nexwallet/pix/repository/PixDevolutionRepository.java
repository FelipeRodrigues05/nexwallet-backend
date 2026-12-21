package dev.labs.nexwallet.pix.repository;

import java.util.Optional;
import java.math.BigDecimal;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import dev.labs.nexwallet.pix.model.PixDevolution;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PixDevolutionRepository extends JpaRepository<PixDevolution, Long> {
    List<PixDevolution> findByRequesterAccountId(Long accountId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from PixDevolution d where d.id = :id")
    Optional<PixDevolution> lockById(@Param("id") Long id);

    /** Requested or returned so far for a transfer: pending and approved devolutions. */
    @Query("select coalesce(sum(d.amount), 0) from PixDevolution d where d.originalTransferId = :transferId "
            + "and d.status in (dev.labs.nexwallet.pix.enums.PixDevolutionStatus.PENDING, dev.labs.nexwallet.pix.enums.PixDevolutionStatus.APPROVED)")
    BigDecimal committedAmount(@Param("transferId") Long transferId);
}
