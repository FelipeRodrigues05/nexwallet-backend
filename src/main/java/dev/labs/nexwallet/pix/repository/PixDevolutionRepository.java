package dev.labs.nexwallet.pix.repository;

import dev.labs.nexwallet.pix.model.PixDevolution;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PixDevolutionRepository extends JpaRepository<PixDevolution, Long> {
    List<PixDevolution> findByRequesterAccountId(Long accountId, Pageable pageable);
}
