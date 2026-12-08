package dev.labs.nexwallet.investment.service;

import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.service.AccountFundsService;
import dev.labs.nexwallet.account.service.FindAccountService;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.investment.dto.RedeemInvestmentDTO;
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
public class RedeemInvestmentService {

    private static final Logger log = LoggerFactory.getLogger(RedeemInvestmentService.class);

    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    @Transactional
    public Account redeem(RedeemInvestmentDTO data) {
        Account investmentAccount = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.INVESTMENT);
        Account checkingAccount   = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.CHECKING);

        if (investmentAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance to redeem investment.");
        }

        accountFundsService.subtractFunds(investmentAccount.getId(), data.amount());
        accountFundsService.addFunds(checkingAccount.getId(), data.amount());

        createTransactionService.create(new CreateTransactionDTO(investmentAccount, TransactionTypeEnum.DEBIT, data.amount(), "INVESTMENT REDEMPTION"));
        createTransactionService.create(new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.CREDIT, data.amount(), "FROM INVESTMENT ACCOUNT"));

        log.info("Investment redeemed: userId={} amount={}", data.userId(), data.amount());
        return findAccountService.getById(investmentAccount.getId());
    }
}
