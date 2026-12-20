package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.dto.DepositDTO;
import dev.labs.nexwallet.account.dto.WithdrawDTO;
import dev.labs.nexwallet.account.enums.AccountTypeEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionTypeEnum;
import dev.labs.nexwallet.transaction.service.CreateTransactionService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Moves money between a user's own checking and savings accounts. Both legs go through one
 * {@link AccountFundsService#transferFunds} call (one compliance screening, one lock, one
 * commit) and are then recorded for the statement; queueing them as two transactions would let
 * one leg be applied without the other.
 */
@Service
@RequiredArgsConstructor
public class AccountMovementService {

    private static final Logger log = LoggerFactory.getLogger(AccountMovementService.class);

    private final FindAccountService findAccountService;
    private final AccountFundsService accountFundsService;
    private final CreateTransactionService createTransactionService;

    @Transactional
    public Account deposit(DepositDTO data) {
        Account checkingAccount = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.CHECKING);
        Account savingsAccount  = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.SAVINGS);

        requireActive(checkingAccount, "Checking account is not active.");
        requireActive(savingsAccount, "Savings account is not active.");

        if (checkingAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance for deposit.");
        }

        accountFundsService.transferFunds(checkingAccount.getId(), savingsAccount.getId(), data.amount());
        createTransactionService.record(
                new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.DEBIT, data.amount(), "TRANSFER TO SAVINGS")
        );
        createTransactionService.record(
                new CreateTransactionDTO(savingsAccount, TransactionTypeEnum.DEPOSIT, data.amount(), "DEPOSIT TO SAVING ACCOUNT")
        );

        log.info("Deposit to savings: userId={} amount={}", data.userId(), data.amount());
        return savingsAccount;
    }

    @Transactional
    public Account withdraw(WithdrawDTO data) {
        Account checkingAccount = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.CHECKING);
        Account savingsAccount  = findAccountService.getFirstByUserAndType(data.userId(), AccountTypeEnum.SAVINGS);

        requireActive(checkingAccount, "Checking account is not active.");
        requireActive(savingsAccount, "Savings account is not active.");

        if (savingsAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance for withdrawal.");
        }

        accountFundsService.transferFunds(savingsAccount.getId(), checkingAccount.getId(), data.amount());
        createTransactionService.record(
                new CreateTransactionDTO(savingsAccount, TransactionTypeEnum.WITHDRAW, data.amount(), "WITHDRAW TO CHECKING ACCOUNT")
        );
        createTransactionService.record(
                new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.CREDIT, data.amount(), "TRANSFER FROM SAVINGS")
        );

        log.info("Withdraw from savings: userId={} amount={}", data.userId(), data.amount());
        return checkingAccount;
    }

    private void requireActive(Account account, String message) {
        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException(message);
        }
    }
}
