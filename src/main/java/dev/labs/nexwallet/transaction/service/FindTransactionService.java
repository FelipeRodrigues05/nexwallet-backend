package dev.labs.nexwallet.transaction.service;

import dev.labs.nexwallet.transaction.dto.TransactionResponseDTO;
import dev.labs.nexwallet.transaction.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class FindTransactionService {

    private final TransactionRepository transactionRepository;

    public List<TransactionResponseDTO> listByAccount(Long accountId) {
        return transactionRepository.findAllByAccountId(accountId)
                .stream()
                .map(TransactionResponseDTO::new)
                .collect(Collectors.toList());
    }
}
