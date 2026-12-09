package dev.labs.nexwallet.boleto.repository;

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

    List<Boleto> findByIssuerAccountId(Long accountId, Pageable pageable);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Boleto b set b.status = :newStatus, b.updatedAt = :now "
            + "where b.status = :currentStatus and b.dueDate < :date")
    int updateStatusWhereDueDateBefore(@Param("currentStatus") BoletoStatus currentStatus,
                                       @Param("newStatus") BoletoStatus newStatus,
                                       @Param("date") LocalDate date,
                                       @Param("now") LocalDateTime now);
}
