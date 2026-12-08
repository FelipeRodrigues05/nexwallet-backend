package dev.labs.nexwallet.domain.service;

import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import dev.labs.nexwallet.common.exception.AccountTypeAlreadyExistsException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.exception.InvalidAccountException;
import dev.labs.nexwallet.common.utils.AccountNumberGenerator;
import dev.labs.nexwallet.domain.dto.account.DepositDTO;
import dev.labs.nexwallet.domain.dto.account.OpenAccountDTO;
import dev.labs.nexwallet.domain.dto.account.WithdrawDTO;
import dev.labs.nexwallet.domain.dto.transaction.CreateTransactionDTO;
import dev.labs.nexwallet.domain.enums.account.AccountStatusEnum;
import dev.labs.nexwallet.domain.enums.account.AccountTypeEnum;
import dev.labs.nexwallet.domain.enums.transaction.TransactionTypeEnum;
import dev.labs.nexwallet.domain.model.Account;
import dev.labs.nexwallet.domain.model.User;
import dev.labs.nexwallet.domain.repository.AccountRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);

    private final AccountRepository accountRepository;
    private final AccountNumberGenerator accountNumberGenerator;
    private final TransactionService transactionService;
    private final UserService userService;

    public Account openAccount(OpenAccountDTO data) {
        User user = this.userService.getById(data.userId());

        if (accountRepository.existsByUserIdAndType(user.getId(), data.type())) {
            throw new AccountTypeAlreadyExistsException(
                    String.format("User already has a %s account", data.type())
            );
        }

        Account account = new Account();
        account.setBalance(BigDecimal.ZERO);
        account.setUser(user);
        account.setType(data.type());
        account.setStatus(AccountStatusEnum.ACTIVE);

        String generatedNumber;
        do {
            generatedNumber = accountNumberGenerator.generateAccount();
        } while (accountRepository.existsByNumber(generatedNumber));

        account.setNumber(generatedNumber);

        Account saved = this.accountRepository.save(account);
        log.info("Account opened: type={} userId={} accountId={}", data.type(), data.userId(), saved.getId());
        return saved;
    }

    @Transactional
    public Account deposit(DepositDTO data) throws AccountNotFoundException {
        Account checkingAccount = this.getFirstByUser(data.userId(), AccountTypeEnum.CHECKING);
        Account savingsAccount  = this.getFirstByUser(data.userId(), AccountTypeEnum.SAVINGS);

        requireActive(checkingAccount, "Checking account is not active.");
        requireActive(savingsAccount, "Savings account is not active.");

        if (checkingAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance for deposit.");
        }

        this.transactionService.create(
                new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.DEBIT, data.amount(), "TRANSFER TO SAVINGS")
        );
        this.transactionService.create(
                new CreateTransactionDTO(savingsAccount, TransactionTypeEnum.DEPOSIT, data.amount(), "DEPOSIT TO SAVING ACCOUNT")
        );

        log.info("Deposit queued: userId={} amount={}", data.userId(), data.amount());
        return savingsAccount;
    }

    @Transactional
    public Account withdraw(WithdrawDTO data) throws AccountNotFoundException, InsufficientFundsException {
        Account checkingAccount = this.getFirstByUser(data.userId(), AccountTypeEnum.CHECKING);
        Account savingsAccount  = this.getFirstByUser(data.userId(), AccountTypeEnum.SAVINGS);

        requireActive(checkingAccount, "Checking account is not active.");
        requireActive(savingsAccount, "Savings account is not active.");

        if (savingsAccount.getBalance().compareTo(data.amount()) < 0) {
            throw new InsufficientFundsException("Insufficient balance for withdrawal.");
        }

        this.transactionService.create(
                new CreateTransactionDTO(savingsAccount, TransactionTypeEnum.WITHDRAW, data.amount(), "WITHDRAW TO CHECKING ACCOUNT")
        );
        this.transactionService.create(
                new CreateTransactionDTO(checkingAccount, TransactionTypeEnum.CREDIT, data.amount(), "TRANSFER FROM SAVINGS")
        );

        log.info("Withdraw queued: userId={} amount={}", data.userId(), data.amount());
        return checkingAccount;
    }

    public void addFunds(Long accountId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        Account account = this.getById(accountId);
        account.setBalance(account.getBalance().add(amount));
        this.accountRepository.save(account);
    }

    public void subtractFunds(Long accountId, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
        Account account = this.getById(accountId);
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds in account");
        }
        account.setBalance(account.getBalance().subtract(amount));
        this.accountRepository.save(account);
    }

    public Account getAccountByNumber(String accountNumber) throws AccountNotFoundException {
        return this.accountRepository.findByNumber(accountNumber).orElseThrow(() -> new AccountNotFoundException(
                String.format("Account with NUMBER %s not found", accountNumber)
        ));
    }

    public Account getById(Long id) throws AccountNotFoundException {
        return this.accountRepository.findById(id).orElseThrow(() -> new AccountNotFoundException(
                String.format("Account with ID %s not found", id)
        ));
    }

    public Account getFirstByUser(Long userId, AccountTypeEnum type) throws AccountNotFoundException {
        return this.accountRepository.findFirstByUserIdAndType(userId, type).orElseThrow(() -> new AccountNotFoundException(
                String.format("No %s account found for user %s", type, userId)
        ));
    }

    private void requireActive(Account account, String message) {
        if (account.getStatus() != AccountStatusEnum.ACTIVE) {
            throw new InvalidAccountException(message);
        }
    }
}
