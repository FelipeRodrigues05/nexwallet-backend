package dev.labs.nexwallet.domain.repository;

import dev.labs.nexwallet.domain.model.Account;
import dev.labs.nexwallet.domain.model.Card;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardRepository extends JpaRepository<Card, String> {
    List<Card> findAllByAccount(Account account);
    Optional<Card> findByNumber(String number);
}
