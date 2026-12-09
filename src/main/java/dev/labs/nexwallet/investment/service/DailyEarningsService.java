package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.utils.IncomeCalculator;
import dev.labs.nexwallet.common.utils.KeysetBatches;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DailyEarningsService {

    private static final Logger log = LoggerFactory.getLogger(DailyEarningsService.class);

    private final AccountRepository accountRepository;
    private final CreateTransactionService createTransactionService;
    private final IncomeCalculator incomeCalculator;
    private final TransactionTemplate transactionTemplate;

    public void processEarnings() {
        double dailyRate = incomeCalculator.daily();

        int processed = KeysetBatches.inTransactionPerBatch(
                transactionTemplate,
                KeysetBatches.DEFAULT_BATCH_SIZE,
                lastId -> accountRepository.findByTypeAndStatusAndIdGreaterThanOrderByIdAsc(
                        AccountTypeEnum.INVESTMENT, AccountStatusEnum.ACTIVE, lastId,
                        Limit.of(KeysetBatches.DEFAULT_BATCH_SIZE)),
                Account::getId,
                batch -> applyEarnings(batch, dailyRate)
        );

        if (processed == 0) {
            log.info("processEarnings: no active investment accounts found, skipping");
            return;
        }
        log.info("Daily earnings processed for {} investment accounts", processed);
    }

    // The earning is a CREDIT transaction; the transaction-worker adds it to the balance
    // (under the account row lock). The balance is not touched here, so it is credited
    // exactly once and this job never races the worker on the account row.
    private void applyEarnings(List<Account> accounts, double dailyRate) {
        BigDecimal rate = BigDecimal.valueOf(dailyRate);
        for (Account account : accounts) {
            if (account.getBalance().compareTo(BigDecimal.ZERO) <= 0) continue;

            BigDecimal earnings = account.getBalance().multiply(rate).setScale(2, RoundingMode.HALF_EVEN);
            if (earnings.signum() <= 0) continue;

            createTransactionService.create(new CreateTransactionDTO(account, TransactionTypeEnum.CREDIT, earnings, "INVESTMENT EARNING"));
        }
    }
}
