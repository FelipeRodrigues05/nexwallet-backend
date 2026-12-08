package dev.labs.nexwallet.pix.repository;

import dev.labs.nexwallet.pix.enums.ScheduledPixStatus;
import dev.labs.nexwallet.pix.model.ScheduledPix;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ScheduledPixRepository extends JpaRepository<ScheduledPix, Long> {
    List<ScheduledPix> findByStatusAndScheduledDateLessThanEqual(ScheduledPixStatus status, LocalDate date);
    List<ScheduledPix> findByFromAccountId(Long accountId);
}
