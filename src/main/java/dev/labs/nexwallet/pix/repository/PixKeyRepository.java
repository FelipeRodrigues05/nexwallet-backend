package dev.labs.nexwallet.pix.repository;

import dev.labs.nexwallet.pix.model.PixKey;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PixKeyRepository extends JpaRepository<PixKey, String> {
    // DICT lookups and PIX transfers read the receiving account and its owner.
    @EntityGraph(attributePaths = {"account", "account.user"})
    Optional<PixKey> findByKey(String key);
    boolean existsByKey(String key);
    long countByAccountId(Long accountId);
    List<PixKey> findAllByAccountId(Long accountId);
}
