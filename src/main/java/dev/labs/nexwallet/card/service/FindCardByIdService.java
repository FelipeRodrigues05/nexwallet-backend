package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.repository.CardRepository;
import dev.labs.nexwallet.common.exception.CardNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class FindCardByIdService {

    private final CardRepository cardRepository;

    public Card getById(String cardId) {
        return cardRepository.findById(cardId).orElseThrow(() ->
                new CardNotFoundException("Card " + cardId + " not found"));
    }
}
