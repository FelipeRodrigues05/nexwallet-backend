package dev.labs.nexwallet.card.repository;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.card.model.Card;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardRepository extends JpaRepository<Card, String> {
    // CardResponseDTO shows the owner's name (card -> account -> user).
    @Override
    @EntityGraph(attributePaths = {"account", "account.user"})
    Optional<Card> findById(String id);

    Optional<Card> findByNumber(String number);

    @EntityGraph(attributePaths = {"account", "account.user"})
    List<Card> findAllByAccount(Account account);
}
