package dev.labs.nexwallet.boleto.repository;

import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import dev.labs.nexwallet.boleto.enums.BoletoStatus;
import dev.labs.nexwallet.boleto.model.Boleto;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BoletoRepository extends JpaRepository<Boleto, Long> {

    Optional<Boleto> findByBoletoCode(String code);

    /**
     * The boleto, locked until the transaction ends: concurrent payments of the same boleto
     * run one after the other, and the second sees it PAID.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from Boleto b where b.boletoCode = :code")
    Optional<Boleto> lockByBoletoCode(@Param("code") String code);

    List<Boleto> findByIssuerAccountId(Long accountId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Boleto b set b.status = :newStatus, b.updatedAt = :now "
            + "where b.status = :currentStatus and b.dueDate < :date")
    int updateStatusWhereDueDateBefore(@Param("currentStatus") BoletoStatus currentStatus,
                                       @Param("newStatus") BoletoStatus newStatus,
                                       @Param("date") LocalDate date,
                                       @Param("now") LocalDateTime now);
}
