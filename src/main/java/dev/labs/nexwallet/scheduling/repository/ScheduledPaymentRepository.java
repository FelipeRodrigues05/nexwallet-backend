package dev.labs.nexwallet.scheduling.repository;

import dev.labs.nexwallet.scheduling.enums.ScheduledPaymentStatus;
import dev.labs.nexwallet.scheduling.model.ScheduledPayment;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ScheduledPaymentRepository extends JpaRepository<ScheduledPayment, Long> {

    List<ScheduledPayment> findByStatusAndScheduledDateLessThanEqualAndIdGreaterThanOrderByIdAsc(ScheduledPaymentStatus status, LocalDate date, Long id, Limit limit);

    List<ScheduledPayment> findByFromAccountId(Long accountId, Pageable pageable);
}
