package dev.labs.nexwallet.card.repository;

import dev.labs.nexwallet.card.model.VirtualCard;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VirtualCardRepository extends JpaRepository<VirtualCard, Long> {
    List<VirtualCard> findByCardAccountId(Long accountId);
    @EntityGraph(attributePaths = "card")
    Optional<VirtualCard> findByCardId(String cardId);
}
