package dev.labs.nexwallet.transaction.service;

import dev.labs.nexwallet.transaction.dto.CreateTransactionDTO;
import dev.labs.nexwallet.transaction.enums.TransactionStatusEnum;
import dev.labs.nexwallet.transaction.messaging.TransactionPublisher;
import dev.labs.nexwallet.transaction.model.Transaction;
import dev.labs.nexwallet.transaction.repository.TransactionRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CreateTransactionService {

    private static final Logger log = LoggerFactory.getLogger(CreateTransactionService.class);

    private final TransactionRepository transactionRepository;
    private final TransactionPublisher transactionPublisher;
    private final TransactionCategorizationService transactionCategorizationService;

    @Transactional
    public void create(CreateTransactionDTO data) {
        Transaction transaction = new Transaction();
        transaction.setAccount(data.account());
        transaction.setType(data.type());
        transaction.setAmount(data.amount());
        transaction.setDescription(data.description() != null ? data.description() : "");
        transaction.setCategory(transactionCategorizationService.categorize(data.description()));
        transaction.setCreatedAt(LocalDateTime.now());
        transaction.setStatus(TransactionStatusEnum.PENDING);

        transactionRepository.save(transaction);
        publishAfterCommit(transaction.getId());

        log.debug("Transaction queued: id={} type={} amount={}", transaction.getId(), data.type(), data.amount());
    }

    // The worker loads the transaction by id, so the message must not arrive before the
    // row is committed (and must not be sent at all if the transaction rolls back).
    private void publishAfterCommit(Long transactionId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            transactionPublisher.publish(transactionId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                transactionPublisher.publish(transactionId);
            }
        });
    }
}
