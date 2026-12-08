package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.investment.dto.ApplyInvestmentDTO;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ApplyInvestmentService {

    private static final Logger log = LoggerFactory.getLogger(ApplyInvestmentService.class);

    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    @Transactional
    public Account apply(ApplyInvestmentDTO data) {
        Account checkingAccount   = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.CHECKING);
        Account investmentAccount = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.INVESTMENT);

        if (checkingAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance to apply investment.");
        }

        accountFundsService.subtractFunds(checkingAccount.getId(), data.amount());
        accountFundsService.addFunds(investmentAccount.getId(), data.amount());

        createTransactionService.create(new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.DEBIT, data.amount(), "TO INVESTMENT ACCOUNT"));
        createTransactionService.create(new CreateTransactionDTO(investmentAccount, TransactionTypeEnum.CREDIT, data.amount(), "FROM CHECKING ACCOUNT"));

        log.info("Investment applied: userId={} amount={}", data.userId(), data.amount());
        return findAccountService.getById(investmentAccount.getId());
    }
}
