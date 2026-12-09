package dev.labs.nexwallet.transaction.service;

import dev.labs.nexwallet.common.exception.TransactionNotFoundException;
import dev.labs.nexwallet.transaction.enums.TransactionStatusEnum;
import dev.labs.nexwallet.transaction.model.Transaction;
import dev.labs.nexwallet.transaction.repository.TransactionRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class CompleteTransactionService {

    private static final Logger log = LoggerFactory.getLogger(CompleteTransactionService.class);

    private final TransactionRepository transactionRepository;

    @Transactional
    public void complete(Long transactionId) {
        Transaction transaction = transactionRepository.findById(transactionId).orElseThrow(() ->
                new TransactionNotFoundException(String.format("Transaction with ID %s not found", transactionId))
        );

        transaction.setStatus(TransactionStatusEnum.COMPLETED);
        transaction.setExecutedAt(LocalDateTime.now());

        transactionRepository.save(transaction);
        log.debug("Transaction completed: id={}", transactionId);
    }
}
