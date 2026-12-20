package dev.labs.nexwallet.split.repository;

import dev.labs.nexwallet.split.model.SplitRefund;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SplitRefundRepository extends JpaRepository<SplitRefund, Long> {

    @EntityGraph(attributePaths = "legs")
    List<SplitRefund> findByPaymentReferenceOrderByIdAsc(String paymentReference);
}
