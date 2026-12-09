package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.card.converter.EncryptionConverter;
import dev.labs.nexwallet.card.enums.CardStatus;
import dev.labs.nexwallet.card.enums.CardType;
import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.repository.CardRepository;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.common.utils.CardNumberGenerator;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class CreateCardService {

    private static final Logger log = LoggerFactory.getLogger(CreateCardService.class);

    private final CardRepository cardRepository;
    private final FindAccountService findAccountService;
    private final EncryptionConverter encryptionConverter;

    @Value("${app.card.credit.default-limit:1000}")
    private BigDecimal creditDefaultLimit;

    @Transactional
    public Card create(Long accountId, CardType cardType) {
        Account account = findAccountService.getById(accountId);

        if (account.getStatus() == AccountStatusEnum.CLOSED || account.getStatus() == AccountStatusEnum.BLOCKED) {
            throw new InvalidAccountException("Your account is not eligible for cards.");
        }

        Card card = new Card();
        card.setAccount(account);
        card.setNumber(encryptionConverter.encrypt(CardNumberGenerator.generateCardNumber()));
        card.setCardType(cardType);
        card.setCvv(encryptionConverter.encrypt(CardNumberGenerator.generateCVV()));
        card.setExpirationDate(CardNumberGenerator.generateExpirationDate());
        card.setCardStatus(CardStatus.ACTIVE);

        if (cardType == CardType.CREDIT) {
            card.setLimitAvailable(creditDefaultLimit);
            card.setUsedLimit(BigDecimal.ZERO);
        }

        Card saved = cardRepository.save(card);
        log.info("Card created: id={} type={} accountId={}", saved.getId(), cardType, accountId);
        return saved;
    }

    public Card block(Card card) {
        card.setCardStatus(CardStatus.BLOCKED);
        cardRepository.save(card);
        log.info("Card blocked: id={}", card.getId());
        // Return the instance we were given: its account/owner are loaded, while the
        // copy returned by merge would hold lazy proxies outside a transaction.
        return card;
    }

    public Card unblock(Card card) {
        card.setCardStatus(CardStatus.ACTIVE);
        cardRepository.save(card);
        log.info("Card unblocked: id={}", card.getId());
        // Return the instance we were given: its account/owner are loaded, while the
        // copy returned by merge would hold lazy proxies outside a transaction.
        return card;
    }
}
