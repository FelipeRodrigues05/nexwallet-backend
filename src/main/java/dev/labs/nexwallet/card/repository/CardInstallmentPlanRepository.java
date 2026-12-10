package dev.labs.nexwallet.card.repository;

import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.model.CardInstallmentPlan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CardInstallmentPlanRepository extends JpaRepository<CardInstallmentPlan, Long> {
    List<CardInstallmentPlan> findByCardAndPaidInstallmentsLessThan(Card card, int totalInstallments);
}
