package dev.labs.nexwallet.pix.repository;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Modifying;
import dev.labs.nexwallet.pix.model.PixQrCode;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PixQrCodeRepository extends JpaRepository<PixQrCode, String> {
    Optional<PixQrCode> findByIdAndActiveTrue(String id);

    /**
     * Uses up a dynamic (single-use) code: 1 if this call deactivated it, 0 if another payment
     * already did. The row stays locked until the transaction ends, and a payment that fails
     * rolls back, which makes the code payable again.
     */
    @Modifying(flushAutomatically = true)
    @Query("update PixQrCode q set q.active = false where q.id = :id and q.active = true")
    int consume(@Param("id") String id);
    List<PixQrCode> findByAccountIdAndActiveTrue(Long accountId);
}
