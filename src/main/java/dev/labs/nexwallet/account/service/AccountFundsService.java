package dev.labs.nexwallet.account.service;

import dev.labs.nexwallet.account.messaging.AccountEventPublisher;
import dev.labs.nexwallet.account.enums.AccountStatusEnum;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient;
import dev.labs.nexwallet.common.exception.AccountNotFoundException;
import dev.labs.nexwallet.common.exception.ComplianceBlockedException;
import dev.labs.nexwallet.common.exception.InsufficientFundsException;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import dev.labs.nexwallet.account.screening.ComplianceScreeningClient.SplitCredit;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * The only place that changes an account balance, and therefore the bank's compliance gate.
 *
 * <p>Every change is first screened by the compliance-engine ({@link ComplianceScreeningClient}),
 * which scores it 0-100 from the customer's history: a rejected or held movement throws
 * before any row is locked, so the caller's whole transaction rolls back. Every change that
 * happens is then published as {@code account.balance-changed}, which feeds that history.
 * A refusal does not mark a surrounding transaction rollback-only ({@code noRollbackFor}):
 * nothing was written yet, and the transaction-worker records the refusal and commits.
 * Callers that let the exception escape still roll back as usual. The same holds for
 * {@link InsufficientFundsException} on {@link #transferFunds}: it is thrown after the
 * lock but before either balance is changed, so a worker can record the failure.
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
    private final ComplianceScreeningClient screeningClient;
    private final AccountEventPublisher accountEventPublisher;
    private final NexWalletMetrics metrics;

    @Transactional(noRollbackFor = ComplianceBlockedException.class)
    public void addFunds(Long accountId, BigDecimal amount) {
        requirePositive(amount);
        screen(amount, null, accountId);
        lockRows(accountId);
        Account account = loadFresh(accountId);
        account.setBalance(account.getBalance().add(amount));
        published(account, amount);
        countAfterCommit("credit", amount);
    }

    @Transactional(noRollbackFor = ComplianceBlockedException.class)
    public void subtractFunds(Long accountId, BigDecimal amount) {
        requirePositive(amount);
        screen(amount, accountId, null);
        lockRows(accountId);
        Account account = loadFresh(accountId);
        debit(account, amount);
        published(account, amount.negate());
        countAfterCommit("debit", amount);
    }

    /** Moves {@code amount} from one account to another in one transaction. */
    @Transactional(noRollbackFor = {ComplianceBlockedException.class, InsufficientFundsException.class})
    public void transferFunds(Long fromAccountId, Long toAccountId, BigDecimal amount) {
        transferFunds(fromAccountId, toAccountId, amount, amount);
    }

    /**
     * Debits {@code debitAmount} from one account and credits {@code creditAmount} to another
     * (they differ when a fee stays with the bank), atomically and in deadlock-safe lock order.
     */
    @Transactional(noRollbackFor = {ComplianceBlockedException.class, InsufficientFundsException.class})
    public void transferFunds(Long fromAccountId, Long toAccountId, BigDecimal debitAmount, BigDecimal creditAmount) {
        requirePositive(debitAmount);
        requirePositive(creditAmount);
        screen(debitAmount, fromAccountId, toAccountId);
        lockRows(fromAccountId, toAccountId);
        Account from = loadFresh(fromAccountId);
        Account to = fromAccountId.equals(toAccountId) ? from : loadFresh(toAccountId);
        debit(from, debitAmount);
        to.setBalance(to.getBalance().add(creditAmount));
        published(from, debitAmount.negate());
        published(to, creditAmount);
        countAfterCommit("transfer", debitAmount);
    }

    /** One recipient of {@link #distributeFunds} and what it receives. */
    public record Credit(Long accountId, BigDecimal amount) {
    }

    /**
     * Debits {@code total} from one account and credits it, in parts, to several others: a split
     * payment. One compliance screening for the whole payment, every row locked in one
     * statement in ascending id order, and all balances commit together. The parts must be
     * positive, go to distinct accounts other than the payer, and add up to {@code total}.
     */
    @Transactional(noRollbackFor = {ComplianceBlockedException.class, InsufficientFundsException.class})
    public void distributeFunds(Long fromAccountId, BigDecimal total, List<Credit> credits) {
        requirePositive(total);
        if (credits == null || credits.isEmpty()) {
            throw new IllegalArgumentException("A split needs at least one recipient");
        }
        BigDecimal sum = BigDecimal.ZERO;
        Set<Long> recipients = new HashSet<>();
        for (Credit credit : credits) {
            requirePositive(credit.amount());
            if (credit.accountId().equals(fromAccountId) || !recipients.add(credit.accountId())) {
                throw new IllegalArgumentException("Split recipients must be distinct and other than the payer");
            }
            sum = sum.add(credit.amount());
        }
        if (sum.compareTo(total) != 0) {
            throw new IllegalArgumentException("Split parts add up to %s, not %s".formatted(sum, total));
        }

        Account payer = findAccountService.getById(fromAccountId);
        List<SplitCredit> screened = new ArrayList<>(credits.size());
        for (Credit credit : credits) {
            screened.add(new SplitCredit(findAccountService.getById(credit.accountId()), credit.amount()));
        }
        screeningClient.screenSplit(total, payer, screened);

        List<Long> ids = new ArrayList<>(recipients);
        ids.add(fromAccountId);
        lockRows(ids.toArray(Long[]::new));
        Account from = loadFresh(fromAccountId);
        debit(from, total);
        published(from, total.negate());
        for (Credit credit : credits) {
            Account to = loadFresh(credit.accountId());
            to.setBalance(to.getBalance().add(credit.amount()));
            published(to, credit.amount());
        }
        countAfterCommit("split", total);
    }

    /** One account's part of {@link #collectFunds}. */
    public record Share(Long accountId, BigDecimal amount) {
    }

    /**
     * What {@link #collectFunds} took from one account: its share, what was actually debited
     * and, for an account that could not pay, what the guarantor covered for it.
     */
    public record Collected(Long accountId, BigDecimal share, BigDecimal debited, BigDecimal coveredByGuarantor) {
    }

    /**
     * Takes a share from several accounts and credits the sum to one: a split payment's refund.
     * A share whose account cannot pay it in full (balance too low, or not active) is paid
     * entirely by {@code guarantorAccountId} instead, so the refund never depends on every
     * recipient still holding the money. If the guarantor cannot pay its own share plus what
     * it covers, nothing moves.
     *
     * <p>The compliance-engine screens the money arriving at the destination; the debits only
     * return money each account received from it. Every row is locked in one statement in
     * ascending id order and all balances commit together.
     *
     * @return one entry per account debited, the guarantor last
     */
    @Transactional(noRollbackFor = {ComplianceBlockedException.class, InsufficientFundsException.class})
    public List<Collected> collectFunds(Long toAccountId, Long guarantorAccountId, List<Share> shares) {
        if (shares == null || shares.isEmpty()) {
            throw new IllegalArgumentException("A refund needs at least one share");
        }
        BigDecimal total = BigDecimal.ZERO;
        BigDecimal guarantorShare = BigDecimal.ZERO;
        Set<Long> accounts = new HashSet<>();
        for (Share share : shares) {
            requirePositive(share.amount());
            if (share.accountId().equals(toAccountId) || !accounts.add(share.accountId())) {
                throw new IllegalArgumentException("Refund shares must come from distinct accounts other than the destination");
            }
            if (share.accountId().equals(guarantorAccountId)) guarantorShare = share.amount();
            total = total.add(share.amount());
        }
        if (guarantorAccountId.equals(toAccountId)) {
            throw new IllegalArgumentException("The guarantor cannot be the destination");
        }

        screeningClient.screen(total, null, findAccountService.getById(toAccountId));

        List<Long> ids = new ArrayList<>(accounts);
        ids.add(guarantorAccountId);
        ids.add(toAccountId);
        lockRows(ids.toArray(Long[]::new));

        // Decide every debit before changing any balance: a guarantor short of funds must
        // leave all balances as they were.
        List<Collected> collected = new ArrayList<>(shares.size() + 1);
        List<Account> debited = new ArrayList<>(shares.size() + 1);
        BigDecimal covered = BigDecimal.ZERO;
        for (Share share : shares) {
            if (share.accountId().equals(guarantorAccountId)) continue;
            Account account = loadFresh(share.accountId());
            boolean canPay = account.getStatus() == AccountStatusEnum.ACTIVE
                    && account.getBalance().compareTo(share.amount()) >= 0;
            if (canPay) {
                collected.add(new Collected(share.accountId(), share.amount(), share.amount(), BigDecimal.ZERO));
                debited.add(account);
            } else {
                covered = covered.add(share.amount());
                collected.add(new Collected(share.accountId(), share.amount(), BigDecimal.ZERO, share.amount()));
            }
        }
        Account guarantor = loadFresh(guarantorAccountId);
        BigDecimal guarantorOwes = guarantorShare.add(covered);
        if (guarantorOwes.signum() > 0) {
            if (guarantor.getBalance().compareTo(guarantorOwes) < 0) {
                throw new InsufficientFundsException("Insufficient funds in the guarantor account to complete the refund");
            }
            collected.add(new Collected(guarantorAccountId, guarantorShare, guarantorOwes, BigDecimal.ZERO));
        }

        for (int i = 0; i < debited.size(); i++) {
            Account account = debited.get(i);
            BigDecimal amount = collected.get(indexOf(collected, account.getId())).debited();
            account.setBalance(account.getBalance().subtract(amount));
            published(account, amount.negate());
        }
        if (guarantorOwes.signum() > 0) {
            guarantor.setBalance(guarantor.getBalance().subtract(guarantorOwes));
            published(guarantor, guarantorOwes.negate());
        }
        Account to = loadFresh(toAccountId);
        to.setBalance(to.getBalance().add(total));
        published(to, total);
        countAfterCommit("refund", total);
        return collected;
    }

    private static int indexOf(List<Collected> collected, Long accountId) {
        for (int i = 0; i < collected.size(); i++) {
            if (collected.get(i).accountId().equals(accountId)) return i;
        }
        throw new IllegalStateException("Account " + accountId + " was not collected");
    }

    /**
     * Asks the compliance-engine before anything is locked, so no row lock is held while
     * waiting for the answer. The balances sent are read without the lock: good enough for
     * scoring, and the debit is still checked against the locked balance afterwards.
     */
    private void screen(BigDecimal amount, Long debitAccountId, Long creditAccountId) {
        Account debit = debitAccountId == null ? null : findAccountService.getById(debitAccountId);
        Account credit = creditAccountId == null ? null : findAccountService.getById(creditAccountId);
        screeningClient.screen(amount, debit, credit);
    }

    /** Flushes so the account carries its new @Version, then writes the event to the outbox. */
    private void published(Account account, BigDecimal signedAmount) {
        entityManager.flush();
        accountEventPublisher.balanceChanged(account, signedAmount);
    }

    /** Counts the movement only if it commits: a rolled-back one moved no money. */
    private void countAfterCommit(String kind, BigDecimal amount) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            metrics.moneyMoved(kind, amount);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                metrics.moneyMoved(kind, amount);
            }
        });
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
