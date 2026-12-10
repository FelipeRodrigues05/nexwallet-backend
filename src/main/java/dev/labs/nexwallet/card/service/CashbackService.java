package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.card.dto.CashbackSummaryDTO;
import dev.labs.nexwallet.card.model.Card;
import dev.labs.nexwallet.card.model.CashbackRecord;
import dev.labs.nexwallet.card.repository.CashbackRepository;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CashbackService {

    private static final Logger log = LoggerFactory.getLogger(CashbackService.class);
    private static final BigDecimal CASHBACK_RATE = new BigDecimal("0.005");

    private final CashbackRepository cashbackRepository;
    private final FindCardByIdService findCardByIdService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    public void recordCashback(Card card, BigDecimal purchaseAmount) {
        BigDecimal cashbackAmount = purchaseAmount.multiply(CASHBACK_RATE).setScale(2, RoundingMode.HALF_UP);

        if (cashbackAmount.compareTo(BigDecimal.ZERO) > 0) {
            CashbackRecord record = new CashbackRecord();
            record.setCard(card);
            record.setTransactionAmount(purchaseAmount);
            record.setCashbackAmount(cashbackAmount);
            record.setCredited(false);

            cashbackRepository.save(record);
            log.info("Cashback recorded: cardId={} purchaseAmount={} cashbackAmount={}", card.getId(), purchaseAmount, cashbackAmount);
        }
    }

    @Transactional
    public BigDecimal creditPending(String cardId) {
        Card card = findCardByIdService.getById(cardId);
        List<CashbackRecord> pendingRecords = cashbackRepository.findByCardIdAndCreditedFalse(cardId);

        if (pendingRecords.isEmpty()) {
            return BigDecimal.ZERO;
        }

        BigDecimal total = pendingRecords.stream()
                .map(CashbackRecord::getCashbackAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        accountFundsService.addFunds(card.getAccount().getId(), total);

        createTransactionService.create(new CreateTransactionDTO(
                card.getAccount(),
                TransactionTypeEnum.CREDIT,
                total,
                "CASHBACK CREDIT"
        ));

        pendingRecords.forEach(record -> record.setCredited(true));
        cashbackRepository.saveAll(pendingRecords);

        log.info("Cashback credited: cardId={} total={} records={}", cardId, total, pendingRecords.size());
        return total;
    }

    public CashbackSummaryDTO getSummary(String cardId) {
        findCardByIdService.getById(cardId);
        List<CashbackRecord> pendingRecords = cashbackRepository.findByCardIdAndCreditedFalse(cardId);

        BigDecimal pendingTotal = pendingRecords.stream()
                .map(CashbackRecord::getCashbackAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return new CashbackSummaryDTO(cardId, pendingTotal, new BigDecimal(pendingRecords.size()));
    }
}
