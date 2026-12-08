package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.card.model.CardBill;
import dev.labs.nexwallet.card.repository.CardBillRepository;
import dev.labs.nexwallet.common.exception.CardBillNotFoundException;
import dev.labs.nexwallet.common.utils.PageRequests;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FindCardBillService {

    private final CardBillRepository cardBillRepository;
    private final AddBillPurchaseService addBillPurchaseService;

    public CardBill getCurrentBill(String cardId) {
        LocalDate today = LocalDate.now();
        return cardBillRepository.findByCardIdAndMonthAndYear(cardId, today.getMonthValue(), today.getYear())
                .orElseGet(() -> addBillPurchaseService.createBill(cardId, today.getMonthValue(), today.getYear()));
    }

    public List<CardBill> listByCard(String cardId, int page, int size) {
        return cardBillRepository.findAllByCardIdOrderByYearDescMonthDesc(cardId, PageRequests.of(page, size));
    }

    public CardBill getById(Long id) {
        return cardBillRepository.findById(id).orElseThrow(() ->
                new CardBillNotFoundException("Card bill with ID " + id + " not found"));
    }
}
