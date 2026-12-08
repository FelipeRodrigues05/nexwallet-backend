package dev.labs.nexwallet.card.repository;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.card.model.Card;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardRepository extends JpaRepository<Card, String> {
    Optional<Card> findByNumber(String number);
    List<Card> findAllByAccount(Account account);
}
