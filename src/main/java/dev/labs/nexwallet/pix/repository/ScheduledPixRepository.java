package dev.labs.nexwallet.pix.repository;

import dev.labs.nexwallet.pix.enums.ScheduledPixStatus;
import dev.labs.nexwallet.pix.model.ScheduledPix;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ScheduledPixRepository extends JpaRepository<ScheduledPix, Long> {
    List<ScheduledPix> findByStatusAndScheduledDateLessThanEqualAndIdGreaterThanOrderByIdAsc(ScheduledPixStatus status, LocalDate date, Long id, Limit limit);
    List<ScheduledPix> findByFromAccountId(Long accountId, Pageable pageable);
}
