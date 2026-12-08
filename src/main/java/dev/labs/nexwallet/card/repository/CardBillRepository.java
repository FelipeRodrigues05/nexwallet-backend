package dev.labs.nexwallet.card.repository;

import dev.labs.nexwallet.card.enums.CardBillStatus;
import dev.labs.nexwallet.card.model.CardBill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CardBillRepository extends JpaRepository<CardBill, Long> {
    Optional<CardBill> findByCardIdAndMonthAndYear(String cardId, int month, int year);
    List<CardBill> findAllByStatusAndMonthAndYear(CardBillStatus status, int month, int year);
    List<CardBill> findAllByCardIdOrderByYearDescMonthDesc(String cardId);
}
