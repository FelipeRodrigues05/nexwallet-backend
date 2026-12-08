package dev.labs.nexwallet.savings.service;

import dev.labs.nexwallet.common.exception.SavingsBoxNotFoundException;
import dev.labs.nexwallet.savings.model.SavingsBox;
import dev.labs.nexwallet.savings.repository.SavingsBoxRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class FindSavingsBoxService {

    private final SavingsBoxRepository savingsBoxRepository;

    public SavingsBox getById(Long id) {
        return savingsBoxRepository.findById(id).orElseThrow(() ->
                new SavingsBoxNotFoundException(String.format("Savings box with ID %s not found", id))
        );
    }

    public List<SavingsBox> listByAccount(Long accountId) {
        return savingsBoxRepository.findAllByAccountId(accountId);
    }
}
