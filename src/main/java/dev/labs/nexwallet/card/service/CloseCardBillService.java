package dev.labs.nexwallet.card.service;

import dev.labs.nexwallet.card.enums.CardBillStatus;
import dev.labs.nexwallet.card.model.CardBill;
import dev.labs.nexwallet.card.repository.CardBillRepository;
import dev.labs.nexwallet.common.utils.KeysetBatches;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CloseCardBillService {

    private static final Logger log = LoggerFactory.getLogger(CloseCardBillService.class);
    private static final BigDecimal MINIMUM_PAYMENT_RATE = new BigDecimal("0.10");
    private static final BigDecimal MINIMUM_PAYMENT_FLOOR = new BigDecimal("10.00");
    private static final int DUE_DATE_DAYS_AFTER_CLOSE = 10;

    private final CardBillRepository cardBillRepository;
    private final TransactionTemplate transactionTemplate;

    public void closeBills(int month, int year) {
        LocalDate dueDate = LocalDate.now().plusDays(DUE_DATE_DAYS_AFTER_CLOSE);
        LocalDateTime closedAt = LocalDateTime.now();

        int closed = KeysetBatches.inTransactionPerBatch(
                transactionTemplate,
                KeysetBatches.DEFAULT_BATCH_SIZE,
                lastId -> cardBillRepository.findByStatusAndMonthAndYearAndIdGreaterThanOrderByIdAsc(
                        CardBillStatus.OPEN, month, year, lastId, Limit.of(KeysetBatches.DEFAULT_BATCH_SIZE)),
                CardBill::getId,
                bills -> {
                    for (CardBill bill : bills) {
                        bill.setStatus(CardBillStatus.CLOSED);
                        bill.setClosedAt(closedAt);
                        bill.setDueDate(dueDate);
                        bill.setMinimumPayment(calculateMinimumPayment(bill.getTotalAmount()));
                    }
                    cardBillRepository.saveAll(bills);
                }
        );

        log.info("Closed {} bills for {}/{}", closed, month, year);
    }

    private BigDecimal calculateMinimumPayment(BigDecimal total) {
        if (total.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        BigDecimal calculated = total.multiply(MINIMUM_PAYMENT_RATE).setScale(2, RoundingMode.HALF_UP);
        return calculated.max(MINIMUM_PAYMENT_FLOOR).min(total);
    }
}
