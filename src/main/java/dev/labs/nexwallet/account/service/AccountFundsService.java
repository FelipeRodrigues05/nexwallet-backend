package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.TreeSet;

/**
 * The only place that changes an account balance.
 *
 * <p>Every change first locks the account rows with {@code SELECT ... FOR NO KEY UPDATE},
 * so concurrent callers (the api and the workers) queue on the row instead of
 * overwriting each other's read-modify-write. The lock lasts until the caller's
 * transaction ends; with no caller transaction, until the method returns.
 *
 * <p>Deadlock mitigation:
 * <ul>
 *   <li>A movement between two accounts goes through {@link #transferFunds}, which locks
 *       both rows in one statement in ascending id order. Two opposite transfers (A→B and
 *       B→A) then wait on the same first row instead of each holding the row the other needs.</li>
 *   <li>{@code NO KEY UPDATE} instead of {@code UPDATE}: only the balance changes, never the
 *       key, so the lock does not block inserts of rows that reference the account through a
 *       foreign key (transactions, transfers, PIX), which take {@code KEY SHARE} on it.</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class AccountFundsService {

    private static final String LOCK_SQL =
            "SELECT id FROM accounts WHERE id IN (:ids) ORDER BY id FOR NO KEY UPDATE";

    private final EntityManager entityManager;
    private final FindAccountService findAccountService;

    @Transactional
    public void addFunds(Long accountId, BigDecimal amount) {
        requirePositive(amount);
        lockRows(accountId);
        Account account = loadFresh(accountId);
        account.setBalance(account.getBalance().add(amount));
    }

    @Transactional
    public void subtractFunds(Long accountId, BigDecimal amount) {
        requirePositive(amount);
        lockRows(accountId);
        Account account = loadFresh(accountId);
        debit(account, amount);
    }

    /** Moves {@code amount} from one account to another in one transaction. */
    @Transactional
    public void transferFunds(Long fromAccountId, Long toAccountId, BigDecimal amount) {
        transferFunds(fromAccountId, toAccountId, amount, amount);
    }

    /**
     * Debits {@code debitAmount} from one account and credits {@code creditAmount} to another
     * (they differ when a fee stays with the bank), atomically and in deadlock-safe lock order.
     */
    @Transactional
    public void transferFunds(Long fromAccountId, Long toAccountId, BigDecimal debitAmount, BigDecimal creditAmount) {
        requirePositive(debitAmount);
        requirePositive(creditAmount);
        lockRows(fromAccountId, toAccountId);
        Account from = loadFresh(fromAccountId);
        Account to = fromAccountId.equals(toAccountId) ? from : loadFresh(toAccountId);
        debit(from, debitAmount);
        to.setBalance(to.getBalance().add(creditAmount));
    }

    private static void debit(Account account, BigDecimal amount) {
        if (account.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient funds in account");
        }
        account.setBalance(account.getBalance().subtract(amount));
    }

    private static void requirePositive(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }

    private void lockRows(Long... accountIds) {
        TreeSet<Long> ids = new TreeSet<>(List.of(accountIds));
        List<?> locked = entityManager.createNativeQuery(LOCK_SQL)
                .setParameter("ids", ids)
                .getResultList();
        if (locked.size() != ids.size()) {
            for (Object id : locked) ids.remove(((Number) id).longValue());
            throw new AccountNotFoundException(String.format("Account with ID %s not found", ids.first()));
        }
    }

    // Refresh after locking: the caller may already hold this account in the persistence
    // context with a balance read before the lock. The managed entity is flushed (with its
    // @Version check) when the transaction commits.
    private Account loadFresh(Long accountId) {
        Account account = findAccountService.getById(accountId);
        entityManager.refresh(account);
        return account;
    }
}
