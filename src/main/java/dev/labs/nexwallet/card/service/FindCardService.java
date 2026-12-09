package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.card.converter.EncryptionConverter;
import dev.labs.nexwallet.card.dto.CardResponseDTO;
import dev.labs.nexwallet.card.enums.CardType;
import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.repository.CardRepository;
import dev.labs.nexwallet.common.exception.CardNotActiveException;
import dev.labs.nexwallet.common.exception.CardNotFoundException;
import dev.labs.nexwallet.common.exception.ExpiredCardException;
import dev.labs.nexwallet.common.exception.InvalidCardTypeException;
import dev.labs.nexwallet.common.exception.InvalidCvvException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FindCardService {

    private final CardRepository cardRepository;
    private final EncryptionConverter encryptionConverter;

    public List<CardResponseDTO> listByAccount(Account account) {
        return cardRepository.findAllByAccount(account)
                .stream()
                .map(CardResponseDTO::new)
                .collect(Collectors.toList());
    }

    public Card validateForPayment(String cardNumber, String cvv, CardType cardType) {
        String encryptedNumber = encryptionConverter.encrypt(cardNumber);
        Card card = cardRepository.findByNumber(encryptedNumber).orElseThrow(() ->
                new CardNotFoundException(String.format("Card with number ending in %s not found",
                        cardNumber.substring(cardNumber.length() - 4)))
        );

        String decryptedCvv = encryptionConverter.decrypt(card.getCvv());
        if (!card.getCardStatus().isUsable()) throw new CardNotActiveException("Card is not active.");
        if (!decryptedCvv.equals(cvv)) throw new InvalidCvvException("Invalid CVV");
        if (card.getExpirationDate().isBefore(LocalDate.now())) throw new ExpiredCardException("Card is expired");
        if (cardType != null && card.getCardType() != cardType) throw new InvalidCardTypeException("Incorrect card type");

        return card;
    }
}
