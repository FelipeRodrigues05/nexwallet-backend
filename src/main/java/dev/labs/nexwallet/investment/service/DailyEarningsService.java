package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.repository.AccountRepository;
import dev.labs.nexwallet.common.utils.IncomeCalculator;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class DailyEarningsService {

    private static final Logger log = LoggerFactory.getLogger(DailyEarningsService.class);

    private final AccountRepository accountRepository;
    private final CreateTransactionService createTransactionService;
    private final IncomeCalculator incomeCalculator;

    @Transactional
    public void processEarnings() {
        List<Account> accounts = accountRepository.findAllByTypeAndStatus(AccountTypeEnum.INVESTMENT, AccountStatusEnum.ACTIVE);

        if (accounts.isEmpty()) {
            log.info("processEarnings: no active investment accounts found, skipping");
            return;
        }

        double dailyRate = incomeCalculator.daily();

        for (Account account : accounts) {
            if (account.getBalance().compareTo(BigDecimal.ZERO) <= 0) continue;

            BigDecimal earnings = account.getBalance().multiply(BigDecimal.valueOf(dailyRate));
            BigDecimal updatedBalance = account.getBalance().add(earnings);

            createTransactionService.create(new CreateTransactionDTO(account, TransactionTypeEnum.FEE, earnings, "INVESTMENT EARNING"));
            account.setBalance(updatedBalance);
        }

        accountRepository.saveAll(accounts);
        log.info("Daily earnings processed for {} investment accounts", accounts.size());
    }
}
